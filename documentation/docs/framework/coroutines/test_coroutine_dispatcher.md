---
id: test_coroutine_dispatcher
title: Test Coroutine Dispatcher
slug: test-coroutine-dispatcher.html
sidebar_label: Test Coroutine Dispatcher
---


A _TestDispatcher_ is a special [CoroutineDispatcher](https://kotlin.github.io/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-coroutine-dispatcher/) provided by
the [kotlinx-coroutines-test](https://github.com/Kotlin/kotlinx.coroutines/blob/master/kotlinx-coroutines-test/README.md) module that allows
developers to control its virtual clock and skip delays.

A _TestDispatcher_ supports the following operations:

  * `currentTime` gets the current virtual time.
  * `runCurrent()` runs the tasks that are scheduled at this point of virtual time.
  * `advanceUntilIdle()` runs all enqueued tasks until there are no more.
  * `advanceTimeBy(timeDelta)` runs the enqueued tasks until the current virtual time advances by timeDelta.


To use a _TestDispatcher_ for a test, you can enable `coroutineTestScope` in test config:

```kotlin
class TestDispatcherTest : FunSpec() {
   init {
      test("foo").config(coroutineTestScope = true) {
         // this test will run with a test dispatcher
      }
   }
}
```

Inside this test, can you retrieve a handle to the scheduler through the extension val `testCoroutineScheduler`.
Using this scheduler, you can then manipulate the time:

```kotlin
import io.kotest.core.test.testCoroutineScheduler

class TestDispatcherTest : FunSpec() {
   init {
      test("advance time").config(coroutineTestScope = true) {
        val duration = 1.days
        // launch a coroutine that would normally sleep for 1 day
        launch {
          delay(duration.inWholeMilliseconds)
        }
        // move the clock on and the delay in the above coroutine will finish immediately.
        testCoroutineScheduler.advanceTimeBy(duration.inWholeMilliseconds)
        val currentTime = testCoroutineScheduler.currentTime
      }
   }
}
```

You can enable a test dispatcher for all tests in a spec by setting `coroutineTestScope` to true at the spec level:


```kotlin
class TestDispatcherTest : FunSpec() {
   init {
      coroutineTestScope = true
      test("this test uses a test dispatcher") {
      }
      test("and so does this test!") {
      }
   }
}
```


Finally, you can enable test dispatchers for all tests in a module by using [ProjectConfig](../project_config.md):

```kotlin
class ProjectConfig : AbstractProjectConfig() {
  override val coroutineTestScope = true
}
```


## Scope of the test dispatcher

The test dispatcher is installed per test case: each test runs in its own `runTest` block, and unless a dispatcher is shared explicitly (see below), each test gets its own scheduler. Virtual time and any coroutines started on one test's scheduler do not carry over to the next test.

Lifecycle callbacks — such as `beforeSpec`, `afterSpec`, `beforeTest`, and `afterTest` — run outside that per-test `runTest` block. Their ambient `coroutineContext` contains Kotest's spec-level event loop dispatcher, not a `TestDispatcher`, so `testCoroutineScheduler` is not available there.


## Dispatchers.setMain and lifecycle callbacks

A common way to test components that bind to `Dispatchers.Main` (for example ViewModels that collect a `stateIn` flow eagerly) is to install a test dispatcher as the `Main` dispatcher. This must be your own `TestDispatcher` created in `beforeSpec`, **not** the dispatcher taken from the ambient `coroutineContext` of the callback:

```kotlin
class ViewModelTest : FunSpec({
   coroutineTestScope = true

   lateinit var viewModel: MyViewModel

   beforeSpec {
      // WRONG: this is Kotest's spec-level event loop, not a TestDispatcher.
      // Coroutines launched onto it — such as the eager `stateIn` collection started when the
      // view model is created below — are never advanced by `testCoroutineScheduler.advanceUntilIdle()`.
      // Dispatchers.setMain(coroutineContext[CoroutineDispatcher]!!)

      // CORRECT: install your own TestDispatcher...
      Dispatchers.setMain(StandardTestDispatcher())
      // ...and create the component afterwards, so it binds to that dispatcher.
      viewModel = MyViewModel()
   }
   afterSpec {
      Dispatchers.resetMain()
   }

   test("advance the view model state") {
      viewModel.onBackPressed()
      testCoroutineScheduler.advanceUntilIdle()
      viewModel.uiState.value shouldBe Page(1)
   }
})
```

When `Dispatchers.Main` is a `TestDispatcher`, `runTest` reuses that dispatcher and its scheduler, so every test in the spec advances the same virtual clock through `testCoroutineScheduler` — including the coroutines started in `beforeSpec`. This is why the working example above can drive an eagerly collected `stateIn` chain from inside each test, while the commented-out version cannot.
