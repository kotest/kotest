package io.kotest.extensions.testcontainers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.install
import io.kotest.core.spec.Order
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.SpecExecutionMode
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.output.OutputFrame
import redis.clients.jedis.JedisPool
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class LazyTestContainerProjectExtensionTest : FunSpec({

   test("specs waiting for the container to start do not starve other specs") {
      val container = SlowStartingContainer(2.seconds)
      val extension = LazyTestContainerProjectExtension(container)
      val gotContainer = AtomicInteger(0)
      val polling = PollingWhileStarting(container)

      // more specs waiting at once than both Dispatchers.Default and Dispatchers.IO have threads
      val waiters = (1..100).map { i ->
         SpecRef.Function({ WaitingSpec(extension, gotContainer) }, WaitingSpec::class, "WaitingSpec$i")
      }
      val pollingRef = SpecRef.Function({ PollingSpec(polling) }, PollingSpec::class, "PollingSpec")

      TestEngineLauncher()
         .withNoOpListener()
         .withProjectConfig(object : AbstractProjectConfig() {
            override val specExecutionMode = SpecExecutionMode.Concurrent
         })
         .withSpecRefs(listOf(pollingRef) + waiters)
         .execute()

      container.starts.get() shouldBe 1
      gotContainer.get() shouldBe 100
      // the polling spec polls every 50ms, so it should see the 2s startup many times, unless no thread is free
      polling.pollsWhileStarting.get() shouldBeGreaterThanOrEqual 5
   }

   test("callers waiting for the container only see it once it has started") {
      val container = SlowStartingContainer(500.milliseconds)
      val extension = LazyTestContainerProjectExtension(container)
      val materialized = extension.mount {}

      val results = coroutineScope {
         (1..10).map { async { materialized.get().also { it.isRunning shouldBe true } } }.awaitAll()
      }

      container.starts.get() shouldBe 1
      results.forEach { it shouldBeSameInstanceAs container }
   }

   test("the configure block of the first install is applied once, before the container is started") {
      val container = SlowStartingContainer(Duration.ZERO)
      val extension = LazyTestContainerProjectExtension(container)
      val configured = mutableListOf<String>()

      val first = extension.mount { configured += "first:running=$isRunning" }
      val second = extension.mount { configured += "second" }
      second.get()
      first.get()

      configured shouldBe listOf("first:running=false")
   }

   test("a spec that never calls get() does not start the container") {
      val container = SlowStartingContainer(Duration.ZERO)
      val extension = LazyTestContainerProjectExtension(container)
      val ran = AtomicInteger(0)

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(listOf(SpecRef.Function({ UnusedContainerSpec(extension, ran) }, UnusedContainerSpec::class, "UnusedContainerSpec")))
         .execute()

      ran.get() shouldBe 1
      container.starts.get() shouldBe 0
      container.stops.get() shouldBe 0
   }

   test("a failed start is retried by the next caller") {
      val container = SlowStartingContainer(Duration.ZERO, failFirstStart = true)
      val materialized = LazyTestContainerProjectExtension(container).mount {}

      shouldThrow<IllegalStateException> { materialized.get() }.message shouldBe "first start fails"
      materialized.get() shouldBeSameInstanceAs container
      container.starts.get() shouldBe 2
   }

   test("the container is stopped once after the test suite, when installed by several specs") {
      val container = SlowStartingContainer(Duration.ZERO)
      val extension = LazyTestContainerProjectExtension(container)
      val gotContainer = AtomicInteger(0)

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(
            SpecRef.Function({ WaitingSpec(extension, gotContainer) }, WaitingSpec::class, "WaitingSpec1"),
            SpecRef.Function({ WaitingSpec(extension, gotContainer) }, WaitingSpec::class, "WaitingSpec2"),
         )
         .execute()

      gotContainer.get() shouldBe 2
      container.isRunning shouldBe false
      container.stops.get() shouldBe 1
   }
})

/**
 * A container whose start blocks the calling thread, as the wait strategy of a real container does, without Docker.
 */
private class SlowStartingContainer(
   private val startup: Duration,
   private val failFirstStart: Boolean = false,
) : GenericContainer<SlowStartingContainer>("kotest/slow-starting:latest") {

   val starts = AtomicInteger(0)

   @Volatile
   var starting = false
      private set

   @Volatile
   private var running = false

   override fun start() {
      val attempt = starts.incrementAndGet()
      starting = true
      try {
         Thread.sleep(startup.inWholeMilliseconds)
         check(!failFirstStart || attempt > 1) { "first start fails" }
         running = true
      } finally {
         starting = false
      }
   }

   val stops = AtomicInteger(0)

   override fun stop() {
      stops.incrementAndGet()
      running = false
   }

   override fun isRunning(): Boolean = running

   override fun followOutput(consumer: Consumer<OutputFrame>) {}
}

private class PollingWhileStarting(private val container: SlowStartingContainer) {
   val pollsWhileStarting = AtomicInteger(0)

   suspend fun pollUntilStarted() {
      // generous upper bound, only reached if the container never starts
      repeat(1200) {
         if (container.isRunning) return
         if (container.starting) pollsWhileStarting.incrementAndGet()
         delay(50.milliseconds)
      }
   }
}

private class WaitingSpec(extension: LazyTestContainerProjectExtension<SlowStartingContainer>, got: AtomicInteger) :
   FunSpec() {
   init {
      val container = install(extension)
      test("uses the container") {
         container.get().isRunning shouldBe true
         got.incrementAndGet()
      }
   }
}

private class UnusedContainerSpec(extension: LazyTestContainerProjectExtension<SlowStartingContainer>, ran: AtomicInteger) :
   FunSpec() {
   init {
      install(extension)
      test("doesn't need the container") { ran.incrementAndGet() }
   }
}

private class PollingSpec(polling: PollingWhileStarting) : FunSpec() {
   init {
      test("keeps polling while the container starts") {
         polling.pollUntilStarted()
      }
   }
}

private val redis = GenericContainer("redis:5.0.3-alpine").apply {
   startupAttempts = 2
   withExposedPorts(6379)
}

private val redisExtension = LazyTestContainerProjectExtension(redis)

@EnabledIf(LinuxOnlyGithubCondition::class)
@Order(1)
class LazyTestContainerProjectExtensionTest1 : FunSpec() {
   init {
      val container = install(redisExtension)

      test("the container is started on the first get()") {
         val c = container.get()
         redis.isRunning shouldBe true
         JedisPool(c.host, c.firstMappedPort).resource["foo"] = "bar"
      }
   }
}

@EnabledIf(LinuxOnlyGithubCondition::class)
@Order(2)
class LazyTestContainerProjectExtensionTest2 : FunSpec() {
   init {
      val container = install(redisExtension)

      test("this spec shares the container from the earlier spec") {
         val c = container.get()
         JedisPool(c.host, c.firstMappedPort).resource["foo"] shouldBe "bar"
      }
   }
}
