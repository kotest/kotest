package io.kotest.engine.test.interceptors

import io.kotest.core.test.TestCase
import io.kotest.core.test.TestScope
import io.kotest.engine.spec.RandomTestCaseOrder
import io.kotest.engine.test.TestResult

/**
 * Attaches the [io.kotest.core.test.TestCaseOrder.Random] seed to the error of a failed test in a
 * spec whose root tests were shuffled, see [RandomTestCaseOrder.attachSeedTo].
 *
 * Must run inside [TestFinishedInterceptor], so the reported result carries the seed.
 */
internal class RandomTestCaseOrderSeedInterceptor(
   private val randomTestCaseOrder: RandomTestCaseOrder,
) : TestExecutionInterceptor {

   override suspend fun intercept(
      testCase: TestCase,
      scope: TestScope,
      test: NextTestExecutionInterceptor
   ): TestResult {
      val result = test(testCase, scope)
      result.errorOrNull?.let { randomTestCaseOrder.attachSeedTo(it, testCase.descriptor.spec().id.value) }
      return result
   }
}
