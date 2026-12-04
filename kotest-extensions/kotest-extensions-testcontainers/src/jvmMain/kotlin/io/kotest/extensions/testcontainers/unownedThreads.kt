package io.kotest.extensions.testcontainers

import com.zaxxer.hikari.HikariConfig
import io.kotest.common.ExperimentalKotest
import io.kotest.engine.test.CurrentTestCase
import org.testcontainers.containers.Container
import org.testcontainers.containers.output.OutputFrame
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.function.Consumer

/**
 * Makes the pool's threads unowned by any spec, for a pool that is shared across specs.
 *
 * HikariCP adds its threads lazily, from whichever spec asks for a connection when one is needed, so with
 * `outputCaptureSpecThreads` enabled those threads, and their output, would otherwise belong to that spec.
 *
 * Call this before applying the user's configuration, so that a thread factory they set takes precedence.
 * The threads are daemon threads, as HikariCP's own are, and are named after the pool.
 */
@OptIn(ExperimentalKotest::class)
internal fun HikariConfig.useUnownedPoolThreads() {
   threadFactory = CurrentTestCase.unownedThreadFactory { runnable ->
      // poolName is read when the thread is created, by which time HikariCP has assigned one if it was unset
      Thread(runnable, "$poolName worker").apply { isDaemon = true }
   }
}

/**
 * Follows the container's output from a thread that belongs to no spec, for a container that is shared across specs.
 *
 * Testcontainers streams a container's output on a thread it starts for that purpose, which lives as long as the
 * container. A thread belongs to the spec that was running where it was created, so with `outputCaptureSpecThreads`
 * enabled, a shared container's output would otherwise go to the tests of the spec that started it. Threads started
 * from a thread created by [CurrentTestCase.unownedThreadFactory] belong to no spec either.
 */
internal fun Container<*>.followOutputUnowned(consumer: Consumer<OutputFrame>) {
   runOnUnownedThread { followOutput(consumer) }
}

/**
 * Runs [block] on a new thread that belongs to no spec, waiting for it to finish, and rethrows what it throws.
 */
@OptIn(ExperimentalKotest::class)
internal fun <T> runOnUnownedThread(block: () -> T): T {
   val task = FutureTask(Callable(block))
   val thread = CurrentTestCase.unownedThreadFactory().newThread(task)
   thread.isDaemon = true
   thread.start()
   return try {
      task.get()
   } catch (e: ExecutionException) {
      throw e.cause ?: e
   }
}
