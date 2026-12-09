package com.sksamuel.kotest.tests.concurrency

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.nondeterministic.eventuallyConfig
import io.kotest.matchers.ints.shouldBeGreaterThan
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Lets a polling test prove it kept running while another test made a genuinely blocking call.
 *
 * Timing assertions (eg "the polling window took < 2.5s") cannot tell starvation apart from a slow,
 * CPU-contended CI runner. This can: a starved test is only resumed after the blocking call returns,
 * so it can never observe the window while it is open.
 */
internal class BlockingWindow {

   private enum class State { NotStarted, Blocking, Done }

   @Volatile
   private var state = State.NotStarted

   fun block(duration: Duration) {
      state = State.Blocking
      try {
         blockCurrentThread(duration)
      } finally {
         state = State.Done
      }
   }

   /**
    * Polls with [eventually] until the blocking call has completed,
    * and asserts that at least one attempt ran while it was in progress.
    */
   suspend fun shouldKeepPollingWhileBlocked() {
      var attemptsWhileBlocked = 0
      eventually(eventuallyConfig {
         // generous upper bound, only reached if the blocking test never runs
         duration = 60.seconds
         interval = 100.milliseconds
      }) {
         if (state == State.Blocking) attemptsWhileBlocked++
         check(state == State.Done) { "keep polling until the blocking call completes" }
      }
      attemptsWhileBlocked shouldBeGreaterThan 0
   }
}
