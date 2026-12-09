package com.sksamuel.kotest.tests.concurrency

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.concurrency.TestExecutionMode
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// Blocks the current (real, OS) thread for the given duration -- unlike delay(), which suspends
// without occupying a thread. Needed to reproduce a genuinely blocking call (eg Thread.sleep,
// blocking IO) rather than a well-behaved suspension point.
internal expect fun blockCurrentThread(duration: Duration)

// see https://github.com/kotest/kotest/issues/6188 -- with TestExecutionMode.Concurrent, a test
// that makes a genuinely blocking call must not starve the timers (delay/eventually) of another
// concurrently running test in the *same* spec. Unlike SpecExecutionMode.Concurrent (which is
// JVM-only -- see TestSuiteScheduler.concurrency()), TestExecutionMode.Concurrent is not gated to
// any platform, so this spec is expected to exercise the same bug identically on Kotlin/Native.
class BlockingCallDoesNotStarveConcurrentTestTest : FunSpec({

   testExecutionMode = TestExecutionMode.Concurrent

   val window = BlockingWindow()

   test("a genuinely blocking call in one test") {
      delay(300) // let the polling test start first
      window.block(3.seconds)
   }

   test("should not starve eventually() in a concurrently running test") {
      window.shouldKeepPollingWhileBlocked()
   }
})
