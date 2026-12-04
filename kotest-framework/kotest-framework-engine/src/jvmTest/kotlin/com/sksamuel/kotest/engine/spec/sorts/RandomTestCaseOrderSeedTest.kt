package com.sksamuel.kotest.engine.spec.sorts

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestCaseOrder
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.SpecExecutionMode
import io.kotest.engine.listener.AbstractTestEngineListener
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.reflect.KClass

class RandomTestCaseOrderSeedTest : FunSpec() {
   init {

      test("the same randomOrderSeed should give the same root test order across engine runs") {
         val a = runAndRecordOrder(seed = 12345L, RandomOrderSpecA::class)
         val b = runAndRecordOrder(seed = 12345L, RandomOrderSpecA::class)
         a.getValue(RandomOrderSpecA::class) shouldBe b.getValue(RandomOrderSpecA::class)
         a.getValue(RandomOrderSpecA::class) shouldNotBe (1..20).map { "a$it" }
      }

      test("different randomOrderSeeds should give different root test orders") {
         val a = runAndRecordOrder(seed = 12345L, RandomOrderSpecA::class)
         val b = runAndRecordOrder(seed = 54321L, RandomOrderSpecA::class)
         a.getValue(RandomOrderSpecA::class) shouldNotBe b.getValue(RandomOrderSpecA::class)
         a.getValue(RandomOrderSpecA::class) shouldContainExactlyInAnyOrder b.getValue(RandomOrderSpecA::class)
      }

      test("a spec's root test order should not change when other specs are added or removed") {
         val alone = runAndRecordOrder(seed = 777L, RandomOrderSpecA::class)
         val withOthers = runAndRecordOrder(
            seed = 777L,
            RandomOrderSpecB::class,
            RandomOrderSpecA::class,
            RandomOrderSpecC::class,
         )
         withOthers.getValue(RandomOrderSpecA::class) shouldBe alone.getValue(RandomOrderSpecA::class)

         val withoutC = runAndRecordOrder(seed = 777L, RandomOrderSpecB::class, RandomOrderSpecA::class)
         withoutC.getValue(RandomOrderSpecB::class) shouldBe withOthers.getValue(RandomOrderSpecB::class)
      }

      test("a spec's root test order should not change when specs run concurrently") {
         val sequential = runAndRecordOrder(
            seed = 999L,
            RandomOrderSpecA::class,
            RandomOrderSpecB::class,
            RandomOrderSpecC::class,
         )
         repeat(3) {
            val concurrent = runAndRecordOrder(
               seed = 999L,
               RandomOrderSpecA::class,
               RandomOrderSpecB::class,
               RandomOrderSpecC::class,
               mode = SpecExecutionMode.Concurrent,
            )
            concurrent shouldBe sequential
         }
      }

      test("an unset seed should be reported, and the reported seed should reproduce the order") {
         val (unseeded, out) = captureStdout { runAndRecordOrder(seed = null, RandomOrderSpecA::class) }
         val reported = Regex("""shuffled using seed (-?\d+)\.""").find(out)?.groupValues?.get(1)?.toLong()
         reported.shouldNotBeNull()

         val replayed = runAndRecordOrder(seed = reported, RandomOrderSpecA::class)
         replayed.getValue(RandomOrderSpecA::class) shouldBe unseeded.getValue(RandomOrderSpecA::class)
      }

      test("the seed should not be reported when no spec uses TestCaseOrder.Random") {
         val (_, out) = captureStdout {
            runAndRecordOrder(seed = null, RandomOrderSpecA::class, order = TestCaseOrder.Sequential)
         }
         out.contains("shuffled using seed") shouldBe false
      }
   }
}

/**
 * Records the order in which root tests are started, per spec class.
 */
private class TestOrderRecorder : AbstractTestEngineListener() {
   private val started = mutableMapOf<KClass<*>, MutableList<String>>()

   val order: Map<KClass<*>, List<String>>
      get() = synchronized(started) { started.mapValues { it.value.toList() } }

   override suspend fun testStarted(testCase: TestCase) {
      synchronized(started) {
         started.getOrPut(testCase.spec::class) { mutableListOf() }.add(testCase.name.name)
      }
   }
}

private suspend fun runAndRecordOrder(
   seed: Long?,
   vararg specs: KClass<out FunSpec>,
   order: TestCaseOrder = TestCaseOrder.Random,
   mode: SpecExecutionMode = SpecExecutionMode.Sequential,
): Map<KClass<*>, List<String>> {
   val config = object : AbstractProjectConfig() {
      override val testCaseOrder = order
      override val randomOrderSeed = seed
      override val specExecutionMode = mode
   }
   val recorder = TestOrderRecorder()
   TestEngineLauncher()
      .withListener(recorder)
      .withProjectConfig(config)
      .withSpecRefs(specs.map { SpecRef.Reference(it) })
      .execute()
   return recorder.order
}

private suspend fun <T> captureStdout(block: suspend () -> T): Pair<T, String> {
   val original = System.out
   val buffer = ByteArrayOutputStream()
   System.setOut(PrintStream(buffer, true))
   val result = try {
      block()
   } finally {
      System.setOut(original)
   }
   return result to buffer.toString()
}

private class RandomOrderSpecA : FunSpec({
   (1..20).forEach { test("a$it") { delay(1) } }
})

private class RandomOrderSpecB : FunSpec({
   (1..20).forEach { test("b$it") { delay(1) } }
})

private class RandomOrderSpecC : FunSpec({
   (1..20).forEach { test("c$it") { delay(1) } }
})
