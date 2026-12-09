package io.kotest.engine.coroutines

import io.kotest.core.spec.Spec
import io.kotest.core.test.TestCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * A [CoroutineDispatcherFactory] that runs every spec and test on the given [dispatcher],
 * including tests launched concurrently via [io.kotest.engine.concurrency.TestExecutionMode.Concurrent].
 *
 * Use it to replace the dispatcher Kotest picks for concurrent execution, for example:
 *
 * ```
 * class ProjectConfig : AbstractProjectConfig() {
 *    override val coroutineDispatcherFactory = FixedCoroutineDispatcherFactory(Dispatchers.IO.limitedParallelism(4))
 * }
 * ```
 *
 * The [dispatcher] is owned by the caller: it is not closed when the test engine completes.
 */
class FixedCoroutineDispatcherFactory(private val dispatcher: CoroutineDispatcher) : CoroutineDispatcherFactory {

   override suspend fun <T> withDispatcher(spec: Spec, f: suspend () -> T): T =
      withContext(dispatcher) { f() }

   override suspend fun <T> withDispatcher(testCase: TestCase, f: suspend () -> T): T =
      withContext(dispatcher) { f() }
}
