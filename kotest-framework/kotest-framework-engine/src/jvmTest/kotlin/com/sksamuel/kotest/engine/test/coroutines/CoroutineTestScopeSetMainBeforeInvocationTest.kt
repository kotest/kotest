package com.sksamuel.kotest.engine.test.coroutines

import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import io.kotest.matchers.collections.shouldHaveSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/**
 * Pins the per-test pattern for `Dispatchers.setMain` with `coroutineTestScope`: install `Main` in
 * `beforeInvocation` and reset it in `afterInvocation`, for root tests only.
 *
 * Unlike `beforeTest`, `beforeInvocation` runs inside the per-test `runTest` block, so the ambient
 * context carries the test's scheduler. Nested tests run inside their root test's `runTest` and share
 * its scheduler, so only the root test sets and resets `Main`: resetting it after a nested test would
 * leave the rest of the enclosing container without a `Main` dispatcher. See #3577.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun BehaviorSpec.setMainPerRootTest(rootSchedulers: MutableSet<TestCoroutineScheduler>) {
   coroutineTestScope = true

   beforeInvocation { testCase, _ ->
      if (testCase.parent == null) {
         Dispatchers.setMain(StandardTestDispatcher(currentCoroutineContext().testCoroutineScheduler))
      }
   }
   afterInvocation { testCase, _ ->
      if (testCase.parent == null) Dispatchers.resetMain()
   }

   Given("a view model created in the root container") {
      rootSchedulers += testCoroutineScheduler
      val viewModel = MainBoundViewModel()
      viewModel.load()
      testCoroutineScheduler.advanceUntilIdle()
      viewModel.state.value shouldBe 1

      When("a nested container uses Main") {
         val nested = MainBoundViewModel()
         nested.load()
         testCoroutineScheduler.advanceUntilIdle()
         nested.state.value shouldBe 1

         Then("so does a nested leaf") {
            val leaf = MainBoundViewModel()
            leaf.load()
            testCoroutineScheduler.advanceUntilIdle()
            leaf.state.value shouldBe 1
         }
      }

      val afterNested = MainBoundViewModel()
      afterNested.load()
      testCoroutineScheduler.advanceUntilIdle()
      afterNested.state.value shouldBe 1
   }

   Given("a second root test") {
      rootSchedulers += testCoroutineScheduler
      Then("it gets its own scheduler") {
         rootSchedulers shouldHaveSize 2
         val viewModel = MainBoundViewModel()
         viewModel.load()
         testCoroutineScheduler.advanceUntilIdle()
         viewModel.state.value shouldBe 1
      }
   }
}

@Isolate
class CoroutineTestScopeSetMainBeforeInvocationTest : BehaviorSpec({
   setMainPerRootTest(singleInstanceRootSchedulers)
})

@Isolate
class CoroutineTestScopeSetMainBeforeInvocationInstancePerRootTest : BehaviorSpec({
   isolationMode = IsolationMode.InstancePerRoot
   setMainPerRootTest(instancePerRootSchedulers)
})

// outside the spec, so that InstancePerRoot's fresh instance per root test still sees the first root's scheduler
private val singleInstanceRootSchedulers = mutableSetOf<TestCoroutineScheduler>()
private val instancePerRootSchedulers = mutableSetOf<TestCoroutineScheduler>()

private class MainBoundViewModel {
   private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
   val state = MutableStateFlow(0)
   fun load() {
      scope.launch {
         delay(500)
         state.value = 1
      }
   }
}
