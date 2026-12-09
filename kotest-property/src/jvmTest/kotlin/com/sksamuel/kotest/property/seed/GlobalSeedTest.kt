package com.sksamuel.kotest.property.seed

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.paths.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.Arb
import io.kotest.property.EdgeConfig
import io.kotest.property.PropTestConfig
import io.kotest.property.PropertyTesting
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import io.kotest.property.default
import io.kotest.property.seed.seedDirectory
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.reflect.KClass

/**
 * Property tests derive their seed from one global seed per run, see `io.kotest.property.seed`.
 */
@EnabledIf(LinuxOnlyGithubCondition::class) // the saved failed seed test writes to the seed directory
class GlobalSeedTest : FunSpec({

   afterTest {
      PropertyTesting.defaultSeed = null
      PropertyTesting.writeFailedSeed = true
      PropertyTesting.failOnSeed = false
      pinnedSeed = null
   }

   test("a supplied global seed should replay the values of every property test") {
      val a = run(globalSeed = 123L, SpecA::class, SpecB::class)
      val b = run(globalSeed = 123L, SpecB::class, SpecA::class)
      a.keys shouldHaveSize 6
      b shouldBe a
   }

   test("different global seeds should give different values") {
      run(globalSeed = 123L, SpecA::class) shouldNotBe run(globalSeed = 456L, SpecA::class)
   }

   test("property tests drawing from the same arb should get different values with a supplied global seed") {
      run(globalSeed = 123L, SpecA::class, SpecB::class).assertAllDifferent()
   }

   test("property tests drawing from the same arb should get different values with a generated global seed") {
      run(globalSeed = null, SpecA::class, SpecB::class).assertAllDifferent()
   }

   test("the seed printed in a failure should replay every property test of the run, and the failure") {
      val (first, message) = runFailing(globalSeed = null)
      val global = Regex("""kotest\.proptest\.default\.seed = (-?\d+)""").find(message)
         .shouldNotBeNull().groupValues[1].toLong()

      val (replayed, replayedMessage) = runFailing(globalSeed = global)
      replayed shouldBe first
      replayedMessage shouldBe message
   }

   test("the per-test seed printed in a failure, pinned in PropTestConfig, should replay that test's values") {
      val (first, message) = runFailing(globalSeed = 123L)
      val seed = Regex("""Repeat this test by using seed (-?\d+)""").find(message)
         .shouldNotBeNull().groupValues[1].toLong()

      pinnedSeed = seed
      val (pinned, _) = runFailing(globalSeed = 123L)
      pinned.getValue("Failing.fails") shouldBe first.getValue("Failing.fails")
   }

   test("a saved failed seed should be the global seed, and replay the same values as supplying it") {
      val seedFile = seedDirectory().resolve("${FailingSpec::class.qualifiedName}_fails")
      try {
         val (first, _) = runFailing(globalSeed = 789L, writeFailedSeed = true)
         seedFile.readText() shouldBe "789"

         val (fromSavedSeed, _) = runFailing(globalSeed = null, writeFailedSeed = true)
         fromSavedSeed.getValue("Failing.fails") shouldBe first.getValue("Failing.fails")
      } finally {
         seedFile.deleteIfExists()
      }
   }

   test("a failure with an explicit PropTestConfig seed should not save a seed") {
      // a saved seed is read back as a global seed, so saving the explicit seed would derive an unrelated seed
      // from it once the explicit seed is removed
      val seedFile = seedDirectory()
         .resolve("${GlobalSeedTest::class.qualifiedName}_a failure with an explicit PropTestConfig seed should not save a seed")
      seedFile.deleteIfExists()
      PropertyTesting.writeFailedSeed = true
      shouldThrowAny { checkAll(PropTestConfig(seed = 42L, iterations = 1), ARB) { error("boom") } }
      seedFile.shouldNotExist()
   }

   test("an explicit PropTestConfig seed should be used as it is") {
      val values = mutableListOf<Int>()
      checkAll(PropTestConfig(seed = 42L, iterations = ITERATIONS), ARB) { values.add(it) }
      values shouldBe ARB.generate(RandomSource.seeded(42L), EdgeConfig.default()).take(ITERATIONS).map { it.value }.toList()
   }

   test("outside a Kotest test the global seed should be used as it is") {
      PropertyTesting.defaultSeed = 42L
      val values = mutableListOf<Int>()
      // a new coroutine, so no test path is in its context
      runBlocking { checkAll(ITERATIONS, ARB) { values.add(it) } }
      values shouldBe ARB.generate(RandomSource.seeded(42L), EdgeConfig.default()).take(ITERATIONS).map { it.value }.toList()
   }

   test("failOnSeed should fail a property test with an explicit seed") {
      PropertyTesting.failOnSeed = true
      val error = runCatching { checkAll(PropTestConfig(seed = 42L, iterations = 1), ARB) { } }.exceptionOrNull()
      error.shouldNotBeNull().message.shouldNotBeNull() shouldContain "failOnSeed"
   }

   test("failOnSeed should not fail a property test run with a supplied global seed") {
      PropertyTesting.failOnSeed = true
      PropertyTesting.defaultSeed = 42L
      checkAll(1, ARB) { }
   }
})

private const val ITERATIONS = 20
private val ARB = Arb.int(0..1_000_000)

/** Generated values, by test (and position of the `checkAll` in it). */
private val recorded = ConcurrentHashMap<String, List<Int>>()

@Volatile
private var pinnedSeed: Long? = null

private suspend fun record(key: String) {
   val values = mutableListOf<Int>()
   checkAll(ITERATIONS, ARB) { values.add(it) }
   recorded[key] = values
}

private fun Map<String, List<Int>>.assertAllDifferent() {
   values.toSet() shouldHaveSize size
}

private suspend fun run(globalSeed: Long?, vararg specs: KClass<out FunSpec>): Map<String, List<Int>> {
   recorded.clear()
   PropertyTesting.writeFailedSeed = false
   PropertyTesting.defaultSeed = globalSeed
   TestEngineLauncher()
      .withListener(CollectingTestEngineListener())
      .withSpecRefs(specs.map { SpecRef.Reference(it) })
      .execute()
   return recorded.toMap()
}

/**
 * Runs [FailingSpec] and returns the recorded values and the failure message of its failing test.
 */
private suspend fun runFailing(
   globalSeed: Long?,
   writeFailedSeed: Boolean = false,
): Pair<Map<String, List<Int>>, String> {
   recorded.clear()
   PropertyTesting.writeFailedSeed = writeFailedSeed
   PropertyTesting.defaultSeed = globalSeed
   val collector = CollectingTestEngineListener()
   TestEngineLauncher()
      .withListener(collector)
      .withSpecRefs(SpecRef.Reference(FailingSpec::class))
      .execute()
   val message = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull().message.shouldNotBeNull()
   return recorded.toMap() to message
}

private class SpecA : FunSpec({
   test("t") { record("A.t") }
   context("ctx") {
      test("t") { record("A.ctx.t") }
   }
   test("two checks") {
      record("A.two checks#0")
      record("A.two checks#1")
   }
})

private class SpecB : FunSpec({
   test("t") { record("B.t") }
   test("t2") { record("B.t2") }
})

private class FailingSpec : FunSpec({
   test("passes") { record("Failing.passes") }
   test("fails") {
      val values = mutableListOf<Int>()
      try {
         checkAll(PropTestConfig(seed = pinnedSeed, iterations = ITERATIONS), ARB) {
            values.add(it)
            it shouldBeLessThan 500_000
         }
      } finally {
         // only the values generated before the failure, not those tried while shrinking
         recorded["Failing.fails"] = values.take(values.indexOfFirst { it >= 500_000 } + 1)
      }
   }
})
