package io.kotest.permutations.seeds

import io.kotest.common.ExperimentalKotest
import io.kotest.core.descriptors.DescriptorPath
import io.kotest.core.descriptors.DescriptorPathContextElement
import io.kotest.permutations.PermutationConfiguration
import io.kotest.permutations.PermutationTesting
import io.kotest.property.seed.PropertySeeds
import io.kotest.property.seed.createSeeds
import kotlinx.coroutines.currentCoroutineContext

@OptIn(ExperimentalKotest::class)
internal object SeedOperations {

   /**
    * Returns the seeds of a permutation test: its explicit seed, or one derived from the global seed
    * shared with property tests, see [createSeeds]. [PermutationTesting.defaultSeed] is the supplied global seed.
    *
    * The seed saved by a failing run is read back only when [PermutationConfiguration.writeFailedSeed] is
    * enabled, which is also what allows a failing run to save it.
    */
   suspend fun createSeeds(configuration: PermutationConfiguration): PropertySeeds =
      createSeeds(configuration.seed, PermutationTesting.defaultSeed) { getFailedSeed(configuration.writeFailedSeed) }

   private suspend fun getFailedSeed(writeFailedSeed: Boolean): Long? {
      if (!writeFailedSeed) return null
      val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return null
      return readSeed(path)
   }

   /**
    * Writes the seed for this test if [writeFailedSeed] is enabled.
    */
   suspend fun writeFailedSeed(writeFailedSeed: Boolean, seed: Long) {
      if (writeFailedSeed) {
         val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return
         writeSeed(path, seed)
      }
   }

   suspend fun clearFailedSeed() {
      val path = currentCoroutineContext()[DescriptorPathContextElement]?.path ?: return
      clearSeed(path)
   }
}

internal expect fun readSeed(path: DescriptorPath): Long?

internal expect fun writeSeed(path: DescriptorPath, seed: Long)

internal expect fun clearSeed(path: DescriptorPath)
