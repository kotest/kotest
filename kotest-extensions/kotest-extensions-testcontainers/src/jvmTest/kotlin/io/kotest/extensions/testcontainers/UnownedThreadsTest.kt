package io.kotest.extensions.testcontainers

import com.zaxxer.hikari.HikariConfig
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.config.OutputCapture
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.AbstractTestEngineListener
import io.kotest.engine.test.CapturedOutput
import io.kotest.matchers.shouldBe
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class UnownedThreadsTest : FunSpec({

   test("pool threads are daemon threads named after the pool, and run their work") {
      val config = HikariConfig()
      config.useUnownedPoolThreads()
      config.poolName = "test-pool"

      val ran = CountDownLatch(1)
      val thread = config.threadFactory.newThread { ran.countDown() }

      thread.isDaemon shouldBe true
      thread.name shouldBe "test-pool worker"
      thread.start()
      ran.await(10, TimeUnit.SECONDS) shouldBe true
   }

   test("runOnUnownedThread returns the block's result and rethrows what it throws") {
      runOnUnownedThread { 42 } shouldBe 42
      shouldThrow<IllegalStateException> { runOnUnownedThread { error("boom") } }.message shouldBe "boom"
   }

   test("a thread started from runOnUnownedThread does not belong to the running spec") {
      val listener = OutputListener()
      TestEngineLauncher()
         .withListener(listener)
         .withProjectConfig(object : AbstractProjectConfig() {
            override val outputCapture = OutputCapture.OnFailure
            override val outputCaptureSpecThreads = true
         })
         .withSpecRefs(SpecRef.Reference(StartsLongLivedThreadsSpec::class))
         .execute()

      // the owned thread is attributed to the spec's running test, as a control; the unowned one is written through
      listener.outputs.getValue("starts long-lived threads").stdout.replace(System.lineSeparator(), "\n") shouldBe
         "own line\nfrom the owned thread\n"
   }
})

private class OutputListener : AbstractTestEngineListener() {
   val outputs = ConcurrentHashMap<String, CapturedOutput>()
   override suspend fun testOutputCaptured(testCase: TestCase, output: CapturedOutput) {
      outputs[testCase.name.name] = output
   }
}

private class StartsLongLivedThreadsSpec : FunSpec() {
   init {
      test("starts long-lived threads") {
         println("own line")
         // like the thread Testcontainers starts to follow a container's output: started where the container is
         // started, and writing later, while the test is still running
         val print = CountDownLatch(1)
         fun longLived(line: String) = Thread { print.await(); println(line) }.apply { start() }
         val owned = longLived("from the owned thread")
         val unowned = runOnUnownedThread { longLived("from the unowned thread") }
         print.countDown()
         owned.join()
         unowned.join()
         error("boom")
      }
   }
}
