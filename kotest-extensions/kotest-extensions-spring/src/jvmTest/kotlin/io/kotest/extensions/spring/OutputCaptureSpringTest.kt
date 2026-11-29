package io.kotest.extensions.spring

import io.kotest.common.ExperimentalKotest
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.config.OutputCapture
import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.AbstractTestEngineListener
import io.kotest.engine.test.CapturedOutput
import io.kotest.engine.test.CurrentTestCase
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.core.task.TaskDecorator
import org.springframework.scheduling.annotation.Async
import org.springframework.scheduling.annotation.AsyncResult
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.stereotype.Component
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.TestContextManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.annotation.PostConstruct
import javax.annotation.PreDestroy

@SpringBootTest(classes = [AsyncApp::class])
@ApplyExtension(SpringExtension::class)
class AsyncCurrentTestSpringTest : FunSpec() {

   @Autowired
   lateinit var service: AsyncService

   init {
      test("an @Async method runs with the test that called it as its current test") {
         service.currentTestName().get() shouldBe "an @Async method runs with the test that called it as its current test"
      }

      test("specs with the same configuration still share one application context") {
         val first = TestContextManager(AsyncCurrentTestSpringTest::class.java).testContext.applicationContext
         val second = TestContextManager(AsyncCurrentTestSpringOtherTest::class.java).testContext.applicationContext
         first shouldBeSameInstanceAs second
      }
   }
}

// only used for its configuration, to check that it shares the context above
@SpringBootTest(classes = [AsyncApp::class])
private class AsyncCurrentTestSpringOtherTest

@SpringBootTest(classes = [AsyncAppWithOwnDecorator::class])
@ApplyExtension(SpringExtension::class)
class OwnTaskDecoratorSpringTest : FunSpec() {

   @Autowired
   lateinit var service: AsyncService

   init {
      test("an application's own task decorator keeps being applied") {
         // on Spring Boot before 4, Kotest adds its decorator only when the application has none,
         // since Spring Boot would otherwise apply neither
         service.decoratedBy().get() shouldBe "own decorator"
         service.currentTestName().get() shouldBe null
      }
   }
}

class SharedContextThreadsSpringTest : FunSpec() {
   init {
      test("threads the application context creates do not belong to the spec that loaded it") {
         val listener = OutputListener()
         TestEngineLauncher()
            .withoutEnvFilters()
            .withListener(listener)
            .withProjectConfig(object : AbstractProjectConfig() {
               override val outputCapture = OutputCapture.OnFailure
               override val outputCaptureSpecThreads = true
            })
            .withSpecRefs(SpecRef.Reference(LoadsContextWithThreadSpec::class))
            .execute()

         // without loading the context on an unowned thread, the context's thread would belong to this spec and
         // its line would be captured as well
         val stdout = listener.outputs.getValue("prints from a context thread").stdout
         stdout shouldContain "own line"
         stdout shouldNotContain "from the context's thread"
      }
   }
}

@SpringBootTest(classes = [ThreadApp::class])
@ApplyExtension(SpringExtension::class)
private class LoadsContextWithThreadSpec : FunSpec() {

   @Autowired
   lateinit var printer: ContextThreadPrinter

   init {
      test("prints from a context thread") {
         println("own line")
         printer.printAndWait("from the context's thread")
         error("boom")
      }
   }
}

class DirtiesBeforeClassSpringTest : FunSpec() {
   init {
      test("the context is loaded after beforeTestClass, so dirtying it before the class does not load it twice") {
         CountingConfig.loads.set(0)
         TestEngineLauncher()
            .withoutEnvFilters()
            .withProjectConfig(object : AbstractProjectConfig() {
               override val outputCapture = OutputCapture.OnFailure
               override val outputCaptureSpecThreads = true
            })
            .withSpecRefs(SpecRef.Reference(DirtiesBeforeClassSpec::class))
            .execute()
            .errors.shouldBeEmpty()
         CountingConfig.loads.get() shouldBe 1
      }
   }
}

@Suppress("DEPRECATION")
@ContextConfiguration(classes = [CountingConfig::class])
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@ApplyExtension(SpringTestExtension::class)
private class DirtiesBeforeClassSpec : FunSpec() {
   init {
      test("a test") {}
   }
}

@Configuration
open class CountingConfig {
   init {
      loads.incrementAndGet()
   }

   companion object {
      val loads = AtomicInteger()
   }
}

private class OutputListener : AbstractTestEngineListener() {
   val outputs = ConcurrentHashMap<String, CapturedOutput>()
   override suspend fun testOutputCaptured(testCase: TestCase, output: CapturedOutput) {
      outputs[testCase.name.name] = output
   }
}

@Component
open class AsyncService {

   @Async
   @OptIn(ExperimentalKotest::class)
   open fun currentTestName(): Future<String?> = AsyncResult(CurrentTestCase.get()?.name?.name)

   @Async
   open fun decoratedBy(): Future<String?> = AsyncResult(DecoratedBy.current.get())
}

object DecoratedBy {
   val current = ThreadLocal<String?>()
}

@SpringBootConfiguration
@EnableAutoConfiguration
@EnableAsync
@Import(AsyncService::class)
open class AsyncApp

@SpringBootConfiguration
@EnableAutoConfiguration
@EnableAsync
@Import(AsyncService::class)
open class AsyncAppWithOwnDecorator {
   @Bean
   open fun ownDecorator(): TaskDecorator = TaskDecorator { runnable ->
      Runnable {
         DecoratedBy.current.set("own decorator")
         try {
            runnable.run()
         } finally {
            DecoratedBy.current.remove()
         }
      }
   }
}

/**
 * Starts a thread when the context is created, like an embedded server or a scheduler does, which prints on request.
 */
@Component
open class ContextThreadPrinter {

   private val requests = java.util.concurrent.LinkedBlockingQueue<Pair<String, CountDownLatch>>()

   private val thread = Thread {
      try {
         while (true) {
            val (line, printed) = requests.take()
            println(line)
            printed.countDown()
         }
      } catch (_: InterruptedException) {
      }
   }.apply { isDaemon = true }

   @PostConstruct
   open fun start() = thread.start()

   @PreDestroy
   open fun stop() = thread.interrupt()

   open fun printAndWait(line: String) {
      val printed = CountDownLatch(1)
      requests.put(line to printed)
      printed.await(10, TimeUnit.SECONDS)
   }
}

@SpringBootConfiguration
@EnableAutoConfiguration
@Import(ContextThreadPrinter::class)
open class ThreadApp
