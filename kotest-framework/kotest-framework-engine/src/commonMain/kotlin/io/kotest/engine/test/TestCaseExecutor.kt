package io.kotest.engine.test

import io.kotest.common.ExperimentalKotest
import io.kotest.common.Platform
import io.kotest.common.platform
import io.kotest.core.Logger
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestScope
import io.kotest.engine.TestEngineContext
import io.kotest.engine.listener.TestEngineListener
import io.kotest.engine.spec.interceptor.SpecContext
import io.kotest.engine.test.interceptors.AssertionModeInterceptor
import io.kotest.engine.test.interceptors.CoroutineDebugProbeInterceptor
import io.kotest.engine.test.interceptors.CoroutineDispatcherFactoryTestInterceptor
import io.kotest.engine.test.interceptors.CoroutineLoggingInterceptor
import io.kotest.engine.test.interceptors.DescriptorPathContextInterceptor
import io.kotest.engine.test.interceptors.HandleSkippedExceptionsTestInterceptor
import io.kotest.engine.test.interceptors.InvocationCountCheckInterceptor
import io.kotest.engine.test.interceptors.InvocationTimeoutInterceptor
import io.kotest.engine.test.interceptors.KotlinTestRunTest
import io.kotest.engine.test.interceptors.LifecycleInterceptor
import io.kotest.engine.test.interceptors.NextTestExecutionInterceptor
import io.kotest.engine.test.interceptors.RandomTestCaseOrderSeedInterceptor
import io.kotest.engine.test.interceptors.SoftAssertInterceptor
import io.kotest.engine.test.interceptors.SupervisorScopeInterceptor
import io.kotest.engine.test.interceptors.TestCaseExtensionInterceptor
import io.kotest.engine.test.interceptors.TestCoroutineInterceptor
import io.kotest.engine.test.interceptors.TestEnabledCheckInterceptor
import io.kotest.engine.test.interceptors.TestFinishedInterceptor
import io.kotest.engine.test.interceptors.TestNameContextInterceptor
import io.kotest.engine.test.interceptors.TimeoutInterceptor
import io.kotest.engine.test.interceptors.blockedThreadTimeoutInterceptor
import io.kotest.engine.test.interceptors.coroutineErrorCollectorInterceptor
import io.kotest.engine.test.interceptors.currentTestCaseInterceptor
import io.kotest.engine.test.interceptors.testInterceptorsForPlatform
import io.kotest.engine.test.listener.TestCaseExecutionListenerToTestEngineListenerAdapter
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.time.TimeSource

/**
 * Executes a single [TestCase].
 *
 * Uses a [TestCaseExecutionListener] to notify callers of events in the test lifecycle.
 *
 */
@OptIn(ExperimentalKotest::class)
internal class TestCaseExecutor(
   private val listener: TestCaseExecutionListener,
   private val context: TestEngineContext,
) {

   /**
    * Creates a [TestCaseExecutor] that delegates test events to the [TestEngineListener] provided
    * by the [TestEngineContext].
    */
   constructor(context: TestEngineContext) : this(
      TestCaseExecutionListenerToTestEngineListenerAdapter(context.listener),
      context
   )

   private val logger = Logger(TestCaseExecutor::class)

   suspend fun execute(testCase: TestCase, testScope: TestScope, specContext: SpecContext): TestResult {
      logger.log { Pair(testCase.name.name, "Executing test with scope $testScope") }

      val timeMark = TimeSource.Monotonic.markNow()

      val isKotlinTestRunTest: Boolean = coroutineContext[KotlinTestRunTest] != null
      val useCoroutineTestScope = context.testConfigResolver.coroutineTestScope(testCase)

      val interceptors = listOfNotNull(
         DescriptorPathContextInterceptor,
         TestNameContextInterceptor,
         FailFastInterceptor(context),
         TestFinishedInterceptor(listener, context.testExtensions()),
         // inside TestFinishedInterceptor, so the reported result carries the seed
         RandomTestCaseOrderSeedInterceptor(context.specConfigResolver.randomTestCaseOrder),
         // inside TestFinishedInterceptor, so captured output is reported before the test is finished,
         // and outside everything else, so output from callbacks and extensions is attributed to the test
         currentTestCaseInterceptor(listener, context.projectConfigResolver, context.testConfigResolver),
         InvocationCountCheckInterceptor(context.testConfigResolver),
         SupervisorScopeInterceptor,
         // the dispatcher factory should run before the before/after callbacks, so they are executed in the right context
         CoroutineDispatcherFactoryTestInterceptor(context.specConfigResolver),
         if (platform == Platform.JVM) coroutineErrorCollectorInterceptor() else null,
         TestEnabledCheckInterceptor(
            context.projectConfigResolver,
            context.specConfigResolver,
            context.testConfigResolver
         ),
         TestCaseExtensionInterceptor(context.testExtensions()),
         LifecycleInterceptor(listener, timeMark, context.testExtensions()),
         AssertionModeInterceptor(context.testConfigResolver),
         SoftAssertInterceptor(context.testConfigResolver),
         CoroutineLoggingInterceptor(context.projectConfigResolver, context.testExtensions()),
         if (platform == Platform.JVM)
            blockedThreadTimeoutInterceptor(timeMark, context.testConfigResolver)
         else null,
         CoroutineDebugProbeInterceptor(context.testConfigResolver),
         TimeoutInterceptor(timeMark, context.testConfigResolver),
         HandleSkippedExceptionsTestInterceptor,
         *testInterceptorsForPlatform().toTypedArray(),
         TestInvocationInterceptor(
            timeMark = timeMark,
            invocationInterceptors = listOfNotNull(
               // Timeout is handled inside TestCoroutineInterceptor if it is enabled
               if (useCoroutineTestScope && !isKotlinTestRunTest)
                  TestCoroutineInterceptor(context.testConfigResolver)
               else
                  InvocationTimeoutInterceptor(context.testConfigResolver),
            ),
            testConfigResolver = context.testConfigResolver,
            testExtensions = context.testExtensions()
         ),
      )

      val base = NextTestExecutionInterceptor { tc, scope ->
         logger.log { Pair(testCase.name.name, "Executing test") }

         // workaround for anyone using delay in a test on wasm
         // https://github.com/Kotlin/kotlinx.coroutines/issues/4239
         withContext(scope.coroutineContext) { }

         tc.test(scope)
         TestResultBuilder.builder().withDuration(timeMark.elapsedNow()).build()
      }

      return interceptors.foldRight(base) { ext, fn ->
         NextTestExecutionInterceptor { tc, tscope -> ext.intercept(tc, tscope, fn) }
      }.invoke(testCase, testScope)
   }
}
