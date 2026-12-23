package io.kotest.assertions.collector

import io.kotest.assertions.ErrorCollectionMode
import io.kotest.assertions.ErrorCollector
import io.kotest.assertions.getAndReplace

/**
 * Runs the given [block] with the specified [mode] for error collection.
 *
 * The original collection mode is restored after the block execution.
 *
 * @param mode the error collection mode to set during the block execution.
 * @param block the code block to execute with the specified error collection mode.
 * @return the result of the block execution.
 */
inline fun <reified T> ErrorCollector.runWithMode(mode: ErrorCollectionMode, block: () -> T): T {
   return getCollectionMode().let { original ->
      setCollectionMode(mode)
      try {
         block()
      } finally {
         setCollectionMode(original)
      }
   }
}

/**
 * Runs element checks for matchers such as `matchEach`, `matchInOrder` and the map matchers,
 * where each element assertion is expected to throw on failure so the matcher can attribute
 * the failure to that element.
 *
 * Errors collected before the checks are set aside and restored afterwards: a nested
 * `assertSoftly` in [ErrorCollectionMode.Hard] mode treats itself as the outermost one, so it
 * throws and clears everything in the collector, which would lose earlier soft failures and
 * make a negated matcher pass on the strength of an unrelated failure.
 *
 * The mode is only switched to [ErrorCollectionMode.Hard] from [ErrorCollectionMode.Soft]:
 * [ErrorCollectionMode.InspectorHard] already throws, and creates cheaper errors.
 */
internal inline fun <T> ErrorCollector.runElementChecks(block: () -> T): T {
   val originalMode = getCollectionMode()
   val originalErrors = getAndReplace(emptyList())
   try {
      if (originalMode == ErrorCollectionMode.Soft) setCollectionMode(ErrorCollectionMode.Hard)
      return block()
   } finally {
      setCollectionMode(originalMode)
      getAndReplace(originalErrors)
   }
}
