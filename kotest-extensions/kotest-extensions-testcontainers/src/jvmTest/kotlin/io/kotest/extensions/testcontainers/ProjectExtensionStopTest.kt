package io.kotest.extensions.testcontainers

import io.kotest.core.extensions.install
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.matchers.shouldBe
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.output.OutputFrame
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer

// see https://github.com/kotest/kotest/issues/6387
class ProjectExtensionStopTest : FunSpec({

   test("a project extension installed by several specs stops its container once, after the test suite") {
      val container = FakeContainer()
      val extension = TestContainerProjectExtension(container)

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs((1..3).map { i ->
            // the fqn is in this package, so Gradle's --tests filter, which also applies to the nested engine, keeps it
            SpecRef.Function(
               { InstallingSpec(extension) },
               InstallingSpec::class,
               "io.kotest.extensions.testcontainers.InstallingSpec$i",
            )
         })
         .execute()

      container.starts.get() shouldBe 1
      container.stops.get() shouldBe 1
   }
})

/**
 * A container that only records starts and stops, so this runs without Docker.
 */
private class FakeContainer : GenericContainer<FakeContainer>("kotest/fake:latest") {
   val starts = AtomicInteger(0)
   val stops = AtomicInteger(0)

   @Volatile
   private var running = false

   override fun start() {
      starts.incrementAndGet()
      running = true
   }

   override fun stop() {
      stops.incrementAndGet()
      running = false
   }

   override fun isRunning(): Boolean = running

   override fun followOutput(consumer: Consumer<OutputFrame>) {}
}

private class InstallingSpec(extension: TestContainerProjectExtension<FakeContainer>) : FunSpec() {
   init {
      val container = install(extension)
      test("uses the container") {
         container.isRunning shouldBe true
      }
   }
}
