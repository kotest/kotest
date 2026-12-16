package com.sksamuel.kotest.engine.test.coroutines

import io.kotest.core.annotation.Isolate
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/**
 * Pins the pattern for using `Dispatchers.setMain` together with `coroutineTestScope`:
 * install your own [StandardTestDispatcher] in `beforeSpec`, and create components that bind
 * to `Dispatchers.Main` afterwards.
 *
 * Lifecycle callbacks run outside the per-test `runTest` scope, so the ambient
 * `coroutineContext` there contains Kotest's spec-level event loop dispatcher and no
 * `TestDispatcher`. Installing that ambient dispatcher on `Dispatchers.Main` leaves eager
 * collectors (for example a `SharingStarted.Eagerly` `stateIn` chain created in `beforeSpec`)
 * on the spec-level event loop, where `testCoroutineScheduler.advanceUntilIdle()` never
 * reaches them. See #3628 and #3577.
 *
 * Since `runTest` reuses a `TestDispatcher` found on `Dispatchers.Main`, all tests in this
 * spec advance the scheduler installed in `beforeSpec` through `testCoroutineScheduler`,
 * so the eager collector runs under the same virtual clock.
 */
@Isolate
@OptIn(ExperimentalCoroutinesApi::class)
class CoroutineTestScopeSetMainBeforeSpecTest : FunSpec({

   coroutineTestScope = true

   lateinit var mainDispatcher: TestDispatcher
   lateinit var viewModel: ViewModel

   beforeSpec {
      mainDispatcher = StandardTestDispatcher()
      Dispatchers.setMain(mainDispatcher)
      viewModel = ViewModel()
   }
   afterSpec { Dispatchers.resetMain() }

   test("initial state is available") {
      viewModel.uiState.value shouldBe 0
   }

   test("state advances through the shared scheduler") {
      viewModel.press()
      testCoroutineScheduler.advanceUntilIdle()
      viewModel.uiState.value shouldBe 1
   }

   test("second press") {
      viewModel.press()
      testCoroutineScheduler.advanceUntilIdle()
      viewModel.uiState.value shouldBe 2
   }

   test("the per-test scheduler is the one installed on Dispatchers.Main") {
      testCoroutineScheduler shouldBe mainDispatcher.scheduler
   }
})

private class ViewModel {
   private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
   private val page = MutableStateFlow(0)
   val uiState: StateFlow<Int> = page.map { it }.stateIn(scope, SharingStarted.Eagerly, 0)
   fun press() {
      page.value += 1
   }
}
