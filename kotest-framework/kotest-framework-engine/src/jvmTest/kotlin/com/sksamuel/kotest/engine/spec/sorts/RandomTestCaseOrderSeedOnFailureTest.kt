package com.sksamuel.kotest.engine.spec.sorts

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCaseOrder
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.errors.ExtensionExceptionExtractor
import io.kotest.engine.extensions.MultipleExceptions
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.test.TestResult
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.reflect.KClass

class RandomTestCaseOrderSeedOnFailureTest : FunSpec() {
   init {

      test("a failed test in a spec using TestCaseOrder.Random should carry the order seed") {
         val collector = run(seed = 12345L, OneFailingTestSpec::class)
         val error = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.orderSeedMarkers().shouldHaveSize(1).single().message.shouldNotBeNull().also {
            it shouldContain "seed 12345"
            it shouldContain OneFailingTestSpec::class.qualifiedName!!
         }
         error.stackTraceToString() shouldContain "seed 12345"
      }

      test("the failure itself should be left unchanged") {
         val collector = run(seed = 12345L, OneFailingTestSpec::class)
         val error = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.shouldBeInstanceOf<AssertionError>()
         error.message shouldBe "boom"
      }

      test("an unset seed should be attached as the seed that was used, and match the reported seed") {
         val (collector, out) = captureStdout { run(seed = null, OneFailingTestSpec::class) }
         val printed = Regex("""shuffled using seed (-?\d+)\.""").find(out)?.groupValues?.get(1).shouldNotBeNull()
         val error = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.orderSeedMarkers().single().message.shouldNotBeNull() shouldContain "seed $printed."
      }

      test("the cause of a failed test should not carry the order seed as well") {
         val collector = run(seed = 12345L, FailureWithCauseSpec::class)
         val error = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.orderSeedMarkers().shouldHaveSize(1)
         generateSequence(error.cause) { it.cause }.toList().shouldNotBeEmpty().forEach { it.orderSeedMarkers().shouldBeEmpty() }
      }

      test("a failed nested test in a spec using TestCaseOrder.Random should carry the order seed once") {
         val collector = run(seed = 12345L, NestedFailingTestSpec::class)
         val error = collector.result("inner fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.orderSeedMarkers().shouldHaveSize(1)
      }

      test("the same exception failing several tests should carry the order seed once") {
         val collector = run(seed = 12345L, SharedExceptionSpec::class)
         val error1 = collector.result("fails 1").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         val error2 = collector.result("fails 2").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error1 shouldBeSameInstanceAs error2
         error1.orderSeedMarkers().shouldHaveSize(1)
      }

      test("passing tests should not be changed") {
         val collector = run(seed = 12345L, OneFailingTestSpec::class)
         collector.result("passes").shouldBeInstanceOf<TestResult.Success>()
         collector.result("also passes").shouldBeInstanceOf<TestResult.Success>()
      }

      test("a failed test in a spec not using TestCaseOrder.Random should not carry the order seed") {
         val collector = run(seed = 12345L, OneFailingTestSpec::class, order = TestCaseOrder.Sequential)
         val error = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.suppressedExceptions.shouldBeEmpty()
      }

      test("an afterSpec failure in a spec using TestCaseOrder.Random should carry the order seed where it is reported") {
         val collector = run(seed = 12345L, AfterSpecFailingSpec::class)
         val error = collector.specs[AfterSpecFailingSpec::class].shouldNotBeNull().errorOrNull.shouldNotBeNull()
         // runners report the unwrapped callback errors (see ExtensionExceptionExtractor), so each must carry it
         ExtensionExceptionExtractor.flatten(error).map { ExtensionExceptionExtractor.resolve(it).second }
            .forEach { it.orderSeedMarkers().shouldHaveSize(1).single().message.shouldNotBeNull() shouldContain "seed 12345" }
      }

      test("several afterSpec failures in a spec using TestCaseOrder.Random should each carry the order seed") {
         val collector = run(seed = 12345L, TwoAfterSpecFailuresSpec::class)
         val error = collector.specs[TwoAfterSpecFailuresSpec::class].shouldNotBeNull().errorOrNull.shouldNotBeNull()
         error.shouldBeInstanceOf<MultipleExceptions>()
         val reported = ExtensionExceptionExtractor.flatten(error).map { ExtensionExceptionExtractor.resolve(it).second }
         reported.shouldHaveSize(2)
         reported.forEach { it.orderSeedMarkers().shouldHaveSize(1) }
      }

      test("an afterSpec failure in a spec not using TestCaseOrder.Random should not carry the order seed") {
         val collector = run(seed = 12345L, AfterSpecFailingSpec::class, order = TestCaseOrder.Sequential)
         val error = collector.specs[AfterSpecFailingSpec::class].shouldNotBeNull().errorOrNull.shouldNotBeNull()
         ExtensionExceptionExtractor.flatten(error).map { ExtensionExceptionExtractor.resolve(it).second }
            .forEach { it.suppressedExceptions.shouldBeEmpty() }
      }
   }
}

private fun Throwable.orderSeedMarkers(): List<Throwable> =
   suppressedExceptions.filter { it.message?.contains("TestCaseOrder.Random") == true }

private suspend fun run(
   seed: Long?,
   spec: KClass<out FunSpec>,
   order: TestCaseOrder = TestCaseOrder.Random,
): CollectingTestEngineListener {
   val config = object : AbstractProjectConfig() {
      override val testCaseOrder = order
      override val randomOrderSeed = seed
   }
   val collector = CollectingTestEngineListener()
   TestEngineLauncher()
      .withListener(collector)
      .withProjectConfig(config)
      .withSpecRefs(SpecRef.Reference(spec))
      .execute()
   return collector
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

private class OneFailingTestSpec : FunSpec({
   test("passes") {}
   test("fails") { throw AssertionError("boom") }
   test("also passes") {}
})

private class FailureWithCauseSpec : FunSpec({
   test("fails") { throw AssertionError("boom", IllegalStateException("root cause")) }
})

private class NestedFailingTestSpec : FunSpec({
   test("passes") {}
   context("outer") {
      test("inner fails") { throw AssertionError("boom") }
   }
})

// a constructor that coroutine stack trace recovery cannot call, so the same instance is reported each time
private class SharedFailure(code: Int) : AssertionError("shared $code")

private class SharedExceptionSpec : FunSpec({
   val shared = SharedFailure(1)
   test("fails 1") { throw shared }
   test("fails 2") { throw shared }
})

private class AfterSpecFailingSpec : FunSpec({
   afterSpec { throw IllegalStateException("after spec boom") }
   test("a") {}
   test("b") {}
})

private class TwoAfterSpecFailuresSpec : FunSpec({
   afterSpec { throw IllegalStateException("after spec boom 1") }
   afterSpec { throw IllegalStateException("after spec boom 2") }
   test("a") {}
   test("b") {}
})
