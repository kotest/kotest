package com.sksamuel.kotest.engine.spec.sorts

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecExecutionOrder
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestCaseOrder
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.config.ProjectConfigResolver
import io.kotest.engine.listener.AbstractTestEngineListener
import io.kotest.engine.spec.DefaultSpecExecutionOrderExtension
import io.kotest.engine.spec.RandomTestCaseOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.random.Random
import kotlin.reflect.KClass

/**
 * Spec ordering with [SpecExecutionOrder.Random] uses the same per-run seed as [TestCaseOrder.Random].
 */
class RandomSpecOrderSeedTest : FunSpec() {
   init {

      test("with no seed configured, specs should be shuffled with the run's fallback seed") {
         val specs = SPECS.map { SpecRef.Reference(it) }
         val config = object : AbstractProjectConfig() {
            override val specExecutionOrder = SpecExecutionOrder.Random
         }
         val sorted = DefaultSpecExecutionOrderExtension(ProjectConfigResolver(config), RandomTestCaseOrder(fallbackSeed = 42L))
            .sort(specs)
         sorted shouldBe specs.shuffled(Random(42L))
      }

      test("a configured seed should be used to shuffle specs as before") {
         val specs = SPECS.map { SpecRef.Reference(it) }
         val config = object : AbstractProjectConfig() {
            override val specExecutionOrder = SpecExecutionOrder.Random
            override val randomOrderSeed = 7L
         }
         val sorted = DefaultSpecExecutionOrderExtension(ProjectConfigResolver(config), RandomTestCaseOrder(fallbackSeed = 42L))
            .sort(specs)
         sorted shouldBe specs.shuffled(Random(7L))
      }

      test("an unset seed should be reported when only specs are shuffled, and the reported seed should repeat the spec order") {
         val (unseeded, out) = captureStdout { run(seed = null, testOrder = TestCaseOrder.Sequential) }
         out shouldContain "SpecExecutionOrder.Random"
         out shouldNotContain "TestCaseOrder.Random"
         val reported = reportedSeed(out)

         val replayed = run(seed = reported, testOrder = TestCaseOrder.Sequential)
         replayed.specs shouldBe unseeded.specs
         run(seed = reported + 1, testOrder = TestCaseOrder.Sequential).specs shouldNotBe unseeded.specs
      }

      test("one reported seed should repeat both the spec order and the root test order") {
         val (unseeded, out) = captureStdout { run(seed = null, testOrder = TestCaseOrder.Random) }
         out shouldContain "SpecExecutionOrder.Random"
         out shouldContain "TestCaseOrder.Random"
         val reported = reportedSeed(out)

         val replayed = run(seed = reported, testOrder = TestCaseOrder.Random)
         replayed.specs shouldBe unseeded.specs
         replayed.tests shouldBe unseeded.tests
      }

      test("the spec order should not be reported when specs are not shuffled") {
         val (_, out) = captureStdout {
            run(seed = null, testOrder = TestCaseOrder.Random, specOrder = SpecExecutionOrder.Lexicographic)
         }
         out shouldContain "TestCaseOrder.Random"
         out shouldNotContain "SpecExecutionOrder.Random"
      }
   }
}

private val SPECS: List<KClass<out FunSpec>> = listOf(
   SpecOrder1::class, SpecOrder2::class, SpecOrder3::class, SpecOrder4::class,
   SpecOrder5::class, SpecOrder6::class, SpecOrder7::class, SpecOrder8::class,
)

private fun reportedSeed(out: String): Long =
   Regex("""shuffled using seed (-?\d+)\.""").find(out)?.groupValues?.get(1)?.toLong().shouldNotBeNull()

private data class Order(val specs: List<String>, val tests: List<String>)

private class OrderRecorder : AbstractTestEngineListener() {
   val specs = mutableListOf<String>()
   val tests = mutableListOf<String>()

   override suspend fun specStarted(ref: SpecRef) {
      synchronized(this) { specs.add(ref.kclass.simpleName!!) }
   }

   override suspend fun testStarted(testCase: TestCase) {
      synchronized(this) { tests.add("${testCase.spec::class.simpleName}.${testCase.name.name}") }
   }
}

private suspend fun run(
   seed: Long?,
   testOrder: TestCaseOrder,
   specOrder: SpecExecutionOrder = SpecExecutionOrder.Random,
): Order {
   val config = object : AbstractProjectConfig() {
      override val specExecutionOrder = specOrder
      override val testCaseOrder = testOrder
      override val randomOrderSeed = seed
   }
   val recorder = OrderRecorder()
   TestEngineLauncher()
      .withListener(recorder)
      .withProjectConfig(config)
      .withSpecRefs(SPECS.map { SpecRef.Reference(it) })
      .execute()
   return Order(recorder.specs.toList(), recorder.tests.toList())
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

private fun FunSpec.tests(prefix: String) {
   (1..5).forEach { test("$prefix$it") { } }
}

private class SpecOrder1 : FunSpec({ tests("a") })
private class SpecOrder2 : FunSpec({ tests("b") })
private class SpecOrder3 : FunSpec({ tests("c") })
private class SpecOrder4 : FunSpec({ tests("d") })
private class SpecOrder5 : FunSpec({ tests("e") })
private class SpecOrder6 : FunSpec({ tests("f") })
private class SpecOrder7 : FunSpec({ tests("g") })
private class SpecOrder8 : FunSpec({ tests("h") })
