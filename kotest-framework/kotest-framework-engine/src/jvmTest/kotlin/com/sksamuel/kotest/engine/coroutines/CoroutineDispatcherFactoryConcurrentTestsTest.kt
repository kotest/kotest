package com.sksamuel.kotest.engine.coroutines

import io.kotest.core.annotation.Issue
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withTests
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.TestExecutionMode
import io.kotest.engine.coroutines.FixedCoroutineDispatcherFactory
import io.kotest.engine.coroutines.ThreadPerSpecCoroutineContextFactory
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.inspectors.forAll
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.string.shouldNotStartWith
import io.kotest.matchers.string.shouldStartWith
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.reflect.KClass

private val threadNames = ConcurrentLinkedQueue<String>()

private fun recordThread() {
   threadNames.add(Thread.currentThread().name)
}

private val threadCounter = AtomicInteger()
private val customDispatcher = Executors.newFixedThreadPool(2) { Thread(it, "custom-pool-${threadCounter.incrementAndGet()}") }
   .asCoroutineDispatcher()

private suspend fun runSpec(spec: KClass<out FunSpec>) {
   threadNames.clear()
   val collector = CollectingTestEngineListener()
   TestEngineLauncher()
      .withListener(collector)
      .withSpecRefs(SpecRef.Reference(spec))
      .execute()
   collector.errors.shouldBeFalse()
   threadNames shouldHaveSize 3
}

@Issue("https://github.com/kotest/kotest/issues/6236")
class CoroutineDispatcherFactoryConcurrentTestsTest : FunSpec({

   context("a configured CoroutineDispatcherFactory decides the dispatcher for concurrently launched tests") {
      withTests(
         nameFn = { it.simpleName!! },
         ThreadPerSpecSingleInstance::class,
         ThreadPerSpecInstancePerRoot::class,
         ThreadPerSpecInstancePerLeaf::class,
         ThreadPerSpecInstancePerTest::class,
      ) { spec: KClass<out FunSpec> ->
         runSpec(spec)
         // the engine's own concurrent dispatcher must not override the factory's dispatcher
         threadNames.forAll { it shouldNotStartWith "DefaultDispatcher-worker" }
      }
   }

   test("FixedCoroutineDispatcherFactory runs concurrently launched tests on the given dispatcher") {
      runSpec(FixedDispatcherSpec::class)
      threadNames.forAll { it shouldStartWith "custom-pool-" }
   }

   afterSpec { customDispatcher.close() }
})

private class FixedDispatcherSpec : FunSpec({
   testExecutionMode = TestExecutionMode.Concurrent
   coroutineDispatcherFactory = FixedCoroutineDispatcherFactory(customDispatcher)
   test("a") { recordThread() }
   test("b") { recordThread() }
   test("c") { recordThread() }
})

private val threeRecordingTests: FunSpec.() -> Unit = {
   testExecutionMode = TestExecutionMode.Concurrent
   coroutineDispatcherFactory = ThreadPerSpecCoroutineContextFactory
   test("a") { recordThread() }
   test("b") { recordThread() }
   test("c") { recordThread() }
}

private class ThreadPerSpecSingleInstance : FunSpec({
   isolationMode = IsolationMode.SingleInstance
   threeRecordingTests()
})

private class ThreadPerSpecInstancePerRoot : FunSpec({
   isolationMode = IsolationMode.InstancePerRoot
   threeRecordingTests()
})

private class ThreadPerSpecInstancePerLeaf : FunSpec({
   @Suppress("DEPRECATION")
   isolationMode = IsolationMode.InstancePerLeaf
   threeRecordingTests()
})

private class ThreadPerSpecInstancePerTest : FunSpec({
   @Suppress("DEPRECATION")
   isolationMode = IsolationMode.InstancePerTest
   threeRecordingTests()
})
