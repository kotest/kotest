package com.sksamuel.kotest.tests.concurrency

import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.style.FunSpec
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

// with SpecExecutionMode.Concurrent, a spec that
// makes a genuinely blocking call must not starve the timers (delay/eventually) of other concurrently
// running specs, since they are scheduled onto their own dispatcher rather than sharing one thread.
// This module is isolated (rather than added to kotest-tests-concurrency-specs) because the multi-second
// Thread.sleep below would otherwise break that module's own project-wide timing assertions.
// shared by the two specs below, which run concurrently with each other
private val specWindow = BlockingWindow()

@EnabledIf(LinuxOnlyGithubCondition::class)
class BlockingConcurrentSpec : FunSpec({
   test("a genuinely blocking call in one spec") {
      // let PollingConcurrentSpec start polling first
      delay(300)
      specWindow.block(3.seconds)
   }
})

@EnabledIf(LinuxOnlyGithubCondition::class)
class PollingConcurrentSpec : FunSpec({
   test("should not starve eventually() in a concurrently running spec") {
      specWindow.shouldKeepPollingWhileBlocked()
   }
})
