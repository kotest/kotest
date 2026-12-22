package io.kotest.raceConditions

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.raceConditions.ParallelRunner.Companion.runInParallel
import java.util.concurrent.BrokenBarrierException
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

class ParallelRunnerFailureTest : StringSpec({

   "completes normally when no task throws" {
      val completed = AtomicInteger(0)
      shouldNotThrowAny {
         runInParallel(
            { runner -> runner.await(); completed.incrementAndGet() },
            { runner -> runner.await(); completed.incrementAndGet() },
         )
      }
      completed.get() shouldBe 2
   }

   "an exception thrown by a task is re-thrown" {
      val thrown = shouldThrow<IllegalStateException> {
         runInParallel(
            { runner -> runner.await(); error("boom") },
            { runner -> runner.await() },
         )
      }
      thrown.message shouldBe "boom"
      thrown.suppressed.toList().shouldBeEmpty()
   }

   "a failing assertion in a task fails the run" {
      val thrown = shouldThrow<AssertionError> {
         runInParallel(
            { runner -> runner.await(); 1 shouldBe 2 },
            { runner -> runner.await() },
         )
      }
      thrown.message shouldContain "expected:<2> but was:<1>"
   }

   "waits for every task to finish before re-throwing" {
      val completed = AtomicInteger(0)
      shouldThrow<IllegalStateException> {
         runInParallel(
            { runner -> runner.await(); error("boom") },
            { runner -> runner.await(); Thread.sleep(100); completed.incrementAndGet() },
         )
      }
      completed.get() shouldBe 1
   }

   "when several tasks throw, the first by task order is thrown and the others are suppressed" {
      val thrown = shouldThrow<IllegalStateException> {
         runInParallel(
            { runner -> runner.await(); Thread.sleep(100); error("first task") },
            { runner -> runner.await(); throw IllegalArgumentException("second task") },
         )
      }
      thrown.message shouldBe "first task"
      thrown.suppressed.toList().shouldHaveSize(1)
      thrown.suppressed.single().shouldBeInstanceOf<IllegalArgumentException>().message shouldBe "second task"
   }

   "a task failing before await is thrown instead of the barrier failures it causes" {
      val thrown = shouldThrow<IllegalStateException> {
         ParallelRunner(
            100L,
            { runner -> runner.await() },
            { _ -> error("failed before await") },
            { runner -> runner.await() },
         ).run()
      }
      thrown.message shouldBe "failed before await"
      thrown.suppressed.map { it::class } shouldContainExactlyInAnyOrder listOf(
         TimeoutException::class,
         BrokenBarrierException::class,
      )
   }

   "barrier failures are thrown when no task failed otherwise" {
      val thrown = shouldThrow<TimeoutException> {
         runInParallel(
            100L,
            { runner -> runner.await() },
            { _ -> },
         )
      }
      thrown.suppressed.toList().shouldBeEmpty()
   }

   "runInParallel uses the given timeout for await" {
      shouldNotThrowAny {
         runInParallel(
            3000L,
            { runner -> Thread.sleep(1200); runner.await() },
            { runner -> runner.await() },
         )
      }
   }
})
