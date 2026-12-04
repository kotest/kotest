package io.kotest.engine.spec

import io.kotest.core.test.TestCaseOrder
import kotlin.concurrent.Volatile
import kotlin.random.Random

/**
 * Shuffles the root tests of a spec for [TestCaseOrder.Random], reproducibly from a seed.
 *
 * One instance is shared by everything in a single engine run. If no seed is configured, [fallbackSeed]
 * is used, so every spec in the run is shuffled from the same seed, which can be reported and fed back
 * in as `randomOrderSeed` to repeat the run's order.
 *
 * Each spec's shuffle is derived from the seed and the spec's fully qualified name, never from a
 * [Random] shared between specs. Specs may run concurrently, so a shared generator would be consumed
 * in a nondeterministic order. Deriving per spec also means adding or removing a spec does not
 * change the order of any other spec.
 */
internal class RandomTestCaseOrder(
   private val fallbackSeed: Long = Random.nextLong(),
) {

   /**
    * The seed used by the most recent shuffle in this run, or null if no spec has been shuffled,
    * so the seed is only reported when it was used.
    */
   @Volatile
   var usedSeed: Long? = null
      private set

   /**
    * Returns the seed in effect for this run: the configured seed if there is one, else [fallbackSeed].
    */
   fun seed(configured: Long?): Long = configured ?: fallbackSeed

   fun <T> shuffle(items: List<T>, seed: Long, specFqn: String): List<T> {
      usedSeed = seed
      return items.shuffled(Random(seed xor fnv1a64(specFqn)))
   }

   companion object {

      /**
       * 64-bit FNV-1a over the UTF-16 code units of [value].
       *
       * Used instead of [String.hashCode] so the derived seed is defined by this code rather than
       * by each platform's string hashing, and so it uses 64 bits rather than 32.
       */
      internal fun fnv1a64(value: String): Long {
         var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325, the FNV-1a 64-bit offset basis
         for (c in value) {
            hash = hash xor c.code.toLong()
            hash *= 0x100000001b3L // the FNV-1a 64-bit prime
         }
         return hash
      }
   }
}
