@file:OptIn(ExperimentalKotest::class)

package io.kotest.property.seed

import io.kotest.common.ExperimentalKotest
import io.kotest.common.KotestInternal
import io.kotest.common.fnv1a64
import io.kotest.core.descriptors.DescriptorPath
import io.kotest.core.descriptors.DescriptorPathContextElement
import io.kotest.property.PropTestConfig
import io.kotest.property.PropertyTesting
import kotlinx.coroutines.currentCoroutineContext
import kotlin.random.Random

/**
 * The seeds of one property test (a `checkAll`/`forAll`, or a `permutations` test).
 *
 * @param derivedSeed the seed this property test generates its values from: derived from [globalSeed],
 *                    or the seed set explicitly on the property test, which is used as it is.
 * @param globalSeed the global seed [derivedSeed] was derived from, or null if [derivedSeed] was set
 *                   explicitly. Supplying it as the global seed repeats the run's values.
 */
@KotestInternal
data class PropertySeeds(val derivedSeed: Long, val globalSeed: Long?) {

   /**
    * The lines of a failure message that tell the user how to repeat this property test, and, for a
    * derived seed, every property test in the run.
    */
   fun repeatInstructions(): String = buildString {
      appendLine("Repeat this test by using seed $derivedSeed")
      if (globalSeed != null && globalSeed != derivedSeed) {
         appendLine("Repeat every property test in this run by using global seed $globalSeed (kotest.proptest.default.seed = $globalSeed)")
      }
   }
}

/**
 * The global seed generated for this run, used when no global seed is supplied.
 *
 * Generated once, so that every property test in the run derives its seed from the same global seed,
 * which a failing property test reports.
 */
private val generatedGlobalSeed: Long by lazy { Random.nextLong() }

/**
 * Returns the seeds of a property test run by `checkAll`/`forAll`, see [createSeeds].
 */
internal suspend fun createSeeds(config: PropTestConfig): PropertySeeds =
   createSeeds(config.seed, PropertyTesting.defaultSeed) { getFailedSeed() }

/**
 * Returns the seeds of a property test.
 *
 * An [explicitSeed] is used as it is. Otherwise the seed is derived from the global seed, which is,
 * in order of precedence: the [suppliedGlobalSeed], the [savedGlobalSeed] of this test if it last
 * failed, or the global seed generated for this run, which is shared by every property test in the run.
 *
 * The derived seed combines the global seed with the identity of the property test: the full path of
 * the test that runs it, and its position among the property tests run by that execution of the test,
 * so two property tests in one test get different seeds. The identity is hashed with [fnv1a64], so a
 * derived seed is the same on every platform. Outside a Kotest test, the global seed is used as it is.
 */
@KotestInternal
suspend fun createSeeds(
   explicitSeed: Long?,
   suppliedGlobalSeed: Long?,
   savedGlobalSeed: suspend () -> Long?,
): PropertySeeds {
   if (explicitSeed != null) return PropertySeeds(explicitSeed, null)
   val global = suppliedGlobalSeed ?: savedGlobalSeed() ?: generatedGlobalSeed
   val element = currentCoroutineContext()[DescriptorPathContextElement]
      ?: return PropertySeeds(global, global)
   return PropertySeeds(deriveSeed(global, element.path, element.nextPropertyTestIndex()), global)
}

internal fun deriveSeed(globalSeed: Long, path: DescriptorPath, index: Int): Long =
   globalSeed xor fnv1a64("${path.value}#$index")

internal suspend fun getFailedSeed(): Long? {
   if (!PropertyTesting.writeFailedSeed) return null
   val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return null
   return readSeed(path)
}

suspend fun writeFailedSeed(seed: Long) {
   if (PropertyTesting.writeFailedSeed) {
      val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return
      writeSeed(path, seed)
   }
}

internal suspend fun clearFailedSeed() {
   val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return
   clearSeed(path)
}

internal expect fun readSeed(path: DescriptorPath): Long?
internal expect fun writeSeed(path: DescriptorPath, seed: Long)
internal expect fun clearSeed(path: DescriptorPath)
