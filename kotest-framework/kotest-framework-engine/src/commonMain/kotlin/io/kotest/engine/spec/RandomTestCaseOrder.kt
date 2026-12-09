package io.kotest.engine.spec

import io.kotest.common.fnv1a64
import io.kotest.core.spec.SpecExecutionOrder
import io.kotest.core.spec.SpecRef
import io.kotest.core.test.TestCaseOrder
import io.kotest.engine.errors.ExtensionExceptionExtractor
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.random.Random

/**
 * Shuffles the root tests of a spec for [TestCaseOrder.Random], and the specs of a run for
 * [SpecExecutionOrder.Random], reproducibly from a seed.
 *
 * One instance is shared by everything in a single engine run. If no seed is configured, [fallbackSeed]
 * is used, so the specs and every spec's root tests in the run are shuffled from the same seed, which
 * can be reported and fed back in as `randomOrderSeed` to repeat the run's order.
 *
 * Each spec's shuffle is derived from the seed and the spec's fully qualified name, never from a
 * [Random] shared between specs. Specs may run concurrently, so a shared generator would be consumed
 * in a nondeterministic order. Deriving per spec also means adding or removing a spec does not
 * change the order of any other spec.
 *
 * A failure in a shuffled spec may depend on that order, so [attachSeedTo] and [attachSeedToSpecError]
 * attach the seed to the failure. The seed is then in the reported result itself (test reports, IDEs, stack traces), not only
 * in the line printed at the end of the run, which build tools drop unless standard output is shown.
 */
@OptIn(ExperimentalAtomicApi::class)
internal class RandomTestCaseOrder(
   private val fallbackSeed: Long = Random.nextLong(),
) {

   /**
    * The seed used by the most recent shuffle of a spec's root tests in this run, or null if no
    * spec's root tests have been shuffled, so the seed is only reported when it was used.
    */
   @Volatile
   var usedSeed: Long? = null
      private set

   /**
    * The seed the specs of this run were shuffled with by [SpecExecutionOrder.Random], or null if
    * they were not shuffled.
    */
   @Volatile
   var specOrderSeed: Long? = null
      private set

   /**
    * Shuffles the specs of this run for [SpecExecutionOrder.Random] with [seed].
    */
   fun shuffleSpecs(specs: List<SpecRef>, seed: Long): List<SpecRef> {
      specOrderSeed = seed
      return RandomSpecSorter(Random(seed)).sort(specs)
   }

   /**
    * Returns the seed in effect for this run: the configured seed if there is one, else [fallbackSeed].
    */
   fun seed(configured: Long?): Long = configured ?: fallbackSeed

   /**
    * The seed each spec's root tests were shuffled with, by spec fully qualified name.
    */
   private val shuffledSpecs = AtomicReference(emptyMap<String, Long>())

   fun <T> shuffle(items: List<T>, seed: Long, specFqn: String): List<T> {
      usedSeed = seed
      while (true) {
         val current = shuffledSpecs.load()
         if (current[specFqn] == seed || shuffledSpecs.compareAndSet(current, current + (specFqn to seed))) break
      }
      return items.shuffled(Random(seed xor fnv1a64(specFqn)))
   }

   /**
    * If the root tests of the spec [specFqn] were shuffled, attaches the seed used to the error of a
    * failed test as a suppressed [RandomTestCaseOrderSeed], so the order can be repeated from the
    * reported failure.
    *
    * A suppressed exception is used, rather than changing the message or cause, so the failure
    * itself is left as the test threw it. An error that already carries the seed is not given it again.
    */
   fun attachSeedTo(error: Throwable, specFqn: String) {
      val seed = shuffledSpecs.load()[specFqn] ?: return
      attach(error, seed, specFqn)
   }

   /**
    * As [attachSeedTo], for the error of a failed spec. Runners report a spec's error unwrapped, one
    * placeholder test per callback error (see [ExtensionExceptionExtractor]), so the seed is also
    * attached to each unwrapped error.
    */
   fun attachSeedToSpecError(error: Throwable, specFqn: String) {
      val seed = shuffledSpecs.load()[specFqn] ?: return
      val reported = ExtensionExceptionExtractor.flatten(error).map { ExtensionExceptionExtractor.resolve(it).second }
      (listOf(error) + reported).distinct().forEach { attach(it, seed, specFqn) }
   }

   private fun attach(error: Throwable, seed: Long, specFqn: String) {
      if (error.suppressedExceptions.none { it is RandomTestCaseOrderSeed }) {
         error.addSuppressed(RandomTestCaseOrderSeed(seed, specFqn))
      }
   }
}

/**
 * Attached, as a suppressed exception, to a failure in a spec whose root tests were shuffled by
 * [TestCaseOrder.Random], to report the seed that repeats the order. It is not itself an error.
 */
internal class RandomTestCaseOrderSeed(seed: Long, specFqn: String) : Throwable(
   "Root tests of $specFqn were shuffled by TestCaseOrder.Random using seed $seed. " +
      "To repeat this order, set randomOrderSeed = $seed in project config, " +
      "or the kotest.framework.random.order.seed system property or environment variable."
) {
   init {
      clearStackTrace()
   }
}

/**
 * Removes the stack trace where the platform records one, as it would only show engine internals.
 */
internal expect fun Throwable.clearStackTrace()
