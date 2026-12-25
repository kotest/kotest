@file:Suppress("RETURN_VALUE_NOT_USED_COERCION")

package io.kotest.permutations.seeds

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.common.ExperimentalKotest
import io.kotest.common.fnv1a64
import io.kotest.core.descriptors.DescriptorPathContextElement
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.paths.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.permutations.PermutationTesting
import io.kotest.permutations.permutations
import io.kotest.property.Arb
import io.kotest.property.PropertyTesting
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.currentCoroutineContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.reflect.KClass

/**
 * Permutation tests derive their seed from the same global seed as property tests, see `io.kotest.property.seed`.
 */
@OptIn(ExperimentalKotest::class)
@EnabledIf(LinuxOnlyGithubCondition::class) // the saved failed seed test writes to the seed directory
class GlobalSeedTest : FunSpec({

   afterTest {
      PermutationTesting.defaultSeed = null
      PermutationTesting.writeFailedSeed = true
      PropertyTesting.writeFailedSeed = true
   }

   test("a supplied global seed should replay the seed of every permutation test") {
      val a = run(globalSeed = 123L, SpecA::class, SpecB::class)
      val b = run(globalSeed = 123L, SpecB::class, SpecA::class)
      a.keys shouldHaveSize 4
      b shouldBe a
      run(globalSeed = 456L, SpecA::class, SpecB::class) shouldNotBe a
   }

   test("permutation tests should get different seeds, with a supplied and with a generated global seed") {
      run(globalSeed = 123L, SpecA::class, SpecB::class).values.toSet() shouldHaveSize 4
      run(globalSeed = null, SpecA::class, SpecB::class).values.toSet() shouldHaveSize 4
   }

   test("a permutation test after a property test in the same test should get the seed of its position") {
      val seeds = run(globalSeed = 123L, MixedSpec::class)
      // checkAll took position #0, so the permutation test is #1
      seeds.getValue("Mixed.second") shouldBe (123L xor fnv1a64("${mixedPath}#1"))
   }

   test("the global seed printed in a failure should replay the failing permutation test") {
      val (first, message) = runFailing(globalSeed = null)
      val global = Regex("""kotest\.proptest\.default\.seed = (-?\d+)""").find(message)
         .shouldNotBeNull().groupValues[1].toLong()
      val derived = Regex("""Repeat this test by using seed (-?\d+)""").find(message)
         .shouldNotBeNull().groupValues[1].toLong()
      derived shouldBe first

      val (replayed, replayedMessage) = runFailing(globalSeed = global)
      replayed shouldBe first
      replayedMessage shouldBe message
   }

   test("a saved failed seed should be the global seed, and replay the same seed as supplying it") {
      val seedFile = seedDirectory().resolve("${FailingSpec::class.qualifiedName}_fails")
      try {
         val (first, _) = runFailing(globalSeed = 789L, writeFailedSeed = true)
         seedFile.readText() shouldBe "789"

         val (fromSavedSeed, _) = runFailing(globalSeed = null, writeFailedSeed = true)
         fromSavedSeed shouldBe first
      } finally {
         seedFile.deleteIfExists()
      }
   }

   test("a saved failed seed should be replayed when only permutations write failed seeds") {
      val seedFile = seedDirectory().resolve("${FailingSpec::class.qualifiedName}_fails")
      try {
         val (first, _) = runFailing(globalSeed = 789L, writeFailedSeed = true, propertyWriteFailedSeed = false)
         seedFile.readText() shouldBe "789"

         val (fromSavedSeed, _) = runFailing(globalSeed = null, writeFailedSeed = true, propertyWriteFailedSeed = false)
         fromSavedSeed shouldBe first
      } finally {
         seedFile.deleteIfExists()
      }
   }

   test("a saved failed seed should not be replayed when the permutation test does not write failed seeds") {
      val seedFile = seedDirectory().resolve("${FailingSpec::class.qualifiedName}_fails")
      try {
         val (first, _) = runFailing(globalSeed = 789L, writeFailedSeed = true)
         seedFile.readText() shouldBe "789"

         // the permutation block turns the failed seed off for this test
         blockWriteFailedSeed = false
         val (notReplayed, _) = runFailing(globalSeed = null, writeFailedSeed = true)
         notReplayed shouldNotBe first
      } finally {
         blockWriteFailedSeed = null
         seedFile.deleteIfExists()
      }
   }

   test("a failure with an explicit seed should not save a seed") {
      // a saved seed is read back as a global seed, so saving the explicit seed would derive an unrelated seed
      // from it once the explicit seed is removed
      val seedFile = seedDirectory()
         .resolve("${GlobalSeedTest::class.qualifiedName}_a failure with an explicit seed should not save a seed")
      seedFile.deleteIfExists()
      PermutationTesting.writeFailedSeed = true
      PropertyTesting.writeFailedSeed = true
      shouldThrowAny {
         permutations {
            seed = 42L
            iterations = 1
            check { error("boom") }
         }
      }
      seedFile.shouldNotExist()
   }

   test("an explicit seed should be used as it is") {
      var seed = 0L
      permutations {
         this.seed = 42L
         iterations = 1
         check { seed = rs.seed }
      }
      seed shouldBe 42L
   }
})

/** The seed of each permutation test, by test (and position). */
private val recorded = ConcurrentHashMap<String, Long>()

@OptIn(ExperimentalKotest::class)
private suspend fun record(key: String) {
   permutations {
      iterations = 1
      check { recorded[key] = rs.seed }
   }
}

private suspend fun run(globalSeed: Long?, vararg specs: KClass<out FunSpec>): Map<String, Long> {
   recorded.clear()
   PermutationTesting.writeFailedSeed = false
   PropertyTesting.writeFailedSeed = false
   PermutationTesting.defaultSeed = globalSeed
   TestEngineLauncher()
      .withListener(CollectingTestEngineListener())
      .withSpecRefs(specs.map { SpecRef.Reference(it) })
      .execute()
   return recorded.toMap()
}

/**
 * Runs [FailingSpec] and returns the seed of its failing permutation test and the failure message.
 *
 * @param writeFailedSeed sets [PermutationTesting.writeFailedSeed], the default of the permutation test
 * @param propertyWriteFailedSeed sets [PropertyTesting.writeFailedSeed]; by default the same value
 */
private suspend fun runFailing(
   globalSeed: Long?,
   writeFailedSeed: Boolean = false,
   propertyWriteFailedSeed: Boolean = writeFailedSeed,
): Pair<Long, String> {
   recorded.clear()
   PermutationTesting.writeFailedSeed = writeFailedSeed
   PropertyTesting.writeFailedSeed = propertyWriteFailedSeed
   PermutationTesting.defaultSeed = globalSeed
   val collector = CollectingTestEngineListener()
   TestEngineLauncher()
      .withListener(collector)
      .withSpecRefs(SpecRef.Reference(FailingSpec::class))
      .execute()
   val message = collector.result("fails").shouldNotBeNull().errorOrNull.shouldNotBeNull().message.shouldNotBeNull()
   return recorded.getValue("Failing.fails") to message
}

private class SpecA : FunSpec({
   test("t") { record("A.t") }
   test("two") {
      record("A.two#0")
      record("A.two#1")
   }
})

private class SpecB : FunSpec({
   test("t") { record("B.t") }
})

@Volatile
private var mixedPath: String? = null

@OptIn(ExperimentalKotest::class)
private class MixedSpec : FunSpec({
   test("second") {
      mixedPath = currentCoroutineContext()[DescriptorPathContextElement]?.path?.value
      checkAll(1, Arb.int()) { }
      record("Mixed.second")
   }
})

@OptIn(ExperimentalKotest::class)
/** When not null, the value [FailingSpec] sets for `writeFailedSeed` inside its permutation block. */
@Volatile
private var blockWriteFailedSeed: Boolean? = null

private class FailingSpec : FunSpec({
   test("fails") {
      permutations {
         iterations = 1
         blockWriteFailedSeed?.let { writeFailedSeed = it }
         check {
            recorded["Failing.fails"] = rs.seed
            error("boom")
         }
      }
   }
})
