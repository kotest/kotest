package io.kotest.engine.spec

import io.kotest.core.test.TestCase
import io.kotest.core.test.isRootTest
import io.kotest.engine.errors.ExtensionExceptionExtractor
import io.kotest.engine.extensions.MultipleExceptions
import io.kotest.engine.test.TestResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A mutable store of results, which can be queried to check if a test has already been run,
 * or if a entire subtree has completed, etc.
 *
 * This class is thread safe, so can be used from multiple test executors concurrently.
 */
internal class TestResults {

   // the presence of a test case in this map indicates that the test has started
   // once the test completes, the result will no longer be null
   private val results = threadSafeMap<TestCase, TestResult?>()

   // errors from the fresh spec instances created by some isolation modes, eg a failed beforeSpec callback
   private val instanceErrors = mutableListOf<Throwable>()
   private val mutex = Mutex()

   fun toMap(): Map<TestCase, TestResult> {
      @Suppress("UNCHECKED_CAST")
      return results.toMap() as Map<TestCase, TestResult>
   }

   /**
    * Returns the results of all tests, or a failure if the seed instance or any fresh instance failed.
    * If there is more than one error, all will be wrapped in a [MultipleExceptions].
    */
   suspend fun toSpecResult(seedResult: Result<*>): Result<Map<TestCase, TestResult>> {
      val seedErrors = seedResult.exceptionOrNull()?.let { ExtensionExceptionExtractor.flatten(it) }.orEmpty()
      val errors = seedErrors + mutex.withLock { instanceErrors.toList() }
      return when (errors.size) {
         0 -> Result.success(toMap())
         1 -> Result.failure(errors.first())
         else -> Result.failure(MultipleExceptions(errors))
      }
   }

   // marks a test as started
   fun started(testCase: TestCase) {
      results[testCase] = null
   }

   // marks a test as completed
   fun completed(testCase: TestCase, result: TestResult) {
      results[testCase] = result
   }

   // records an error from a fresh spec instance, other than a test failure
   suspend fun instanceFailed(t: Throwable) {
      mutex.withLock { instanceErrors += ExtensionExceptionExtractor.flatten(t) }
   }

   fun isStarted(testCase: TestCase): Boolean {
      return results.contains(testCase)
   }

   /**
    * Returns true if any test has failed.
    */
   fun hasErrorOrFailure(): Boolean {
      return results.values.any { it?.isErrorOrFailure == true }
   }

   /**
    * Returns true if for a given test case, all started child tests have been completed.
    */
   fun isSubtreeComplete(testCase: TestCase): Boolean {
      return children(testCase).all { result(it) != null }
   }

   fun roots(): Map<TestCase, TestResult?> {
      return results.filter { it.key.isRootTest() }
   }

   fun rootsCompleted(): Boolean {
      return results.none { it.key.isRootTest() && it.value == null }
   }

   private fun result(testCase: TestCase): TestResult? {
      return results.toList().firstOrNull { it.first.descriptor == testCase.descriptor }?.second
   }

   /**
    * Returns all the immediate children of the given test case.
    */
   fun children(testCase: TestCase): Set<TestCase> {
      return results.filter { it.key.descriptor.isChildOf(testCase.descriptor) }.keys
   }
}

expect fun <K, V> threadSafeMap(): MutableMap<K, V>
