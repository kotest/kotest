package io.kotest.raceConditions

import java.util.concurrent.BrokenBarrierException
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/**
 * Runs each task on its own thread. Tasks call [await] to wait until every task has reached the same point,
 * which makes it possible to reproduce race conditions deterministically.
 *
 * @param timeoutInMs how long [await] waits for the other tasks before failing with a [TimeoutException].
 */
class ParallelRunner(
   private val timeoutInMs: Long,
   vararg tasks: (runner: ParallelRunner) -> Unit) {
   private val tasks = tasks.toList()
   private val barrier = CyclicBarrier(tasks.size)

   constructor(vararg tasks: (runner: ParallelRunner) -> Unit): this(1000L, *(tasks))

   /**
    * Starts every task on its own thread and waits for all of them to finish.
    *
    * If any task throws, the failure is re-thrown once all threads have finished. When several tasks fail,
    * the first failure by task order is thrown and the others are added to it as suppressed exceptions.
    * Barrier failures ([TimeoutException], [BrokenBarrierException]) are usually caused by another task
    * failing before it reached [await], so any other failure takes precedence over them.
    */
   fun run() {
      val failures = arrayOfNulls<Throwable>(tasks.size)
      val threads = tasks.mapIndexed { index, task ->
         thread(start = true) {
            try {
               task(this)
            } catch (t: Throwable) {
               failures[index] = t
            }
         }
      }
      threads.forEach { it.join() }

      val thrown = failures.filterNotNull().distinct()
      val primary = thrown.firstOrNull { !it.isBarrierFailure() } ?: thrown.firstOrNull() ?: return
      thrown.filter { it !== primary }.forEach(primary::addSuppressed)
      throw primary
   }

   /**
    * Waits until every task has called [await], or fails with a [TimeoutException] after `timeoutInMs`.
    * Once one task times out, the barrier is broken and the other waiting tasks fail with a [BrokenBarrierException].
    */
   fun await() = barrier.await(timeoutInMs, TimeUnit.MILLISECONDS)

   private fun Throwable.isBarrierFailure() = this is TimeoutException || this is BrokenBarrierException

   companion object {
      /**
       * Runs [tasks] in parallel, see [ParallelRunner.run]. [ParallelRunner.await] times out after 1 second.
       */
      fun runInParallel(vararg tasks: (runner: ParallelRunner) -> Unit) {
         ParallelRunner(*(tasks)).run()
      }

      /**
       * Runs [tasks] in parallel, see [ParallelRunner.run]. [ParallelRunner.await] times out after [timeoutInMs].
       */
      fun runInParallel(timeoutInMs: Long, vararg tasks: (runner: ParallelRunner) -> Unit) {
         ParallelRunner(timeoutInMs, *(tasks)).run()
      }
   }
}
