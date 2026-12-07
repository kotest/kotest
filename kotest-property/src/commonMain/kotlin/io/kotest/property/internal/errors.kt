package io.kotest.property.internal

import io.kotest.assertions.print.print
import io.kotest.property.seed.PropertySeeds

/**
 * Generates an [AssertionError] for a property test without arg details and then throws it.
 */
internal fun throwPropertyTestAssertionError(
   e: Throwable, // the underlying failure reason,
   attempts: Int,
   seeds: PropertySeeds,
): Unit = throw propertyAssertionError(e, attempts, seeds, emptyList(), false)

@Deprecated(
   "Provide the global seed as well, so the failure reports how to repeat the run. Use the overload taking derivedSeed and globalSeed.",
   ReplaceWith("throwPropertyTestAssertionError(results, e, attempts, seed, null, outputHexForUnprintableChars)"),
)
fun throwPropertyTestAssertionError(
   results: List<ShrinkResult<Any?>>,
   e: Throwable,
   attempts: Int,
   seed: Long,
   outputHexForUnprintableChars: Boolean,
) {
   throwPropertyTestAssertionError(results, e, attempts, seed, null, outputHexForUnprintableChars)
}

/**
 * Generates an [AssertionError] for a property test with arg details and then throws it.
 *
 * @param results the reduced (shrunk) values along with the initial values
 * @param e the underlying failure reason
 * @param attempts the iteration count at the time of failure
 * @param derivedSeed the seed the property test generated its values from
 * @param globalSeed the global seed [derivedSeed] was derived from, or null if the seed was set explicitly
 *                   in [io.kotest.property.PropTestConfig.seed]
 */
fun throwPropertyTestAssertionError(
   results: List<ShrinkResult<Any?>>,
   e: Throwable,
   attempts: Int,
   derivedSeed: Long,
   globalSeed: Long?,
   outputHexForUnprintableChars: Boolean,
) {
   throw propertyAssertionError(e, attempts, PropertySeeds(derivedSeed, globalSeed), results, outputHexForUnprintableChars)
}

/**
 * Generates an [AssertionError] for a failed property test.
 *
 * If the failure cause carries expected/actual diff values (e.g. from a matcher backed by OpenTest4J
 * on the JVM, or [io.kotest.assertions.KotestAssertionFailedError] on other platforms), those values
 * are propagated to the resulting error so that IDEs such as IntelliJ display a "click to see diff" link.
 *
 * @param e the test failure cause
 * @param attempt the iteration count at the time of failure
 * @param results the inputs that the test failed for
 */
internal fun propertyAssertionError(
   e: Throwable,
   attempt: Int,
   seeds: PropertySeeds,
   results: List<ShrinkResult<Any?>>,
   outputHexForUnprintableChars: Boolean,
): Throwable {
   val finalCause = results.fold(e) { t, result -> result.cause ?: t }
   val message = propertyTestFailureMessage(attempt, results, seeds, e, outputHexForUnprintableChars)
   return createPropertyAssertionError(message, finalCause)
}

/**
 * Creates an [AssertionError] for a property test failure, preserving any expected/actual
 * values present on [cause] so that IDEs can render a diff for the outer error.
 */
internal expect fun createPropertyAssertionError(message: String, cause: Throwable): AssertionError

/**
 * Generates a property test failure message with details of the args that failed, any shrinks
 * that took place, and the exception throw by the failing test.
 */
internal fun propertyTestFailureMessage(
   attempt: Int,
   results: List<ShrinkResult<Any?>>,
   seeds: PropertySeeds,
   cause: Throwable,
   outputHexForUnprintableChars: Boolean,
): String {
   val sb = StringBuilder()
   sb.append("Property failed after $attempt attempts\n")
   if (results.isNotEmpty()) {
      sb.append("\n")
      results.withIndex().forEach { (index, result) ->
         val initialPrintable = result.initial.print().value.let {
            if (outputHexForUnprintableChars) it.escapeUnprintable() else it
         }
         val shrinkPrintable = result.shrink.print().value.let {
            if (outputHexForUnprintableChars) it.escapeUnprintable() else it
         }

         val input: String = if (result.initial == result.shrink) {
            "\tArg ${index}: $initialPrintable"
         } else {
            "\tArg ${index}: $shrinkPrintable (shrunk from $initialPrintable)"
         }
         sb.append(input)
         sb.append("\n")
      }
   }
   sb.append("\n")
   sb.append(seeds.repeatInstructions())
   // Per-arg shrink paths: positions in [RTree.children] traversed at each level. Printed only
   // when at least one arg actually shrunk, so non-shrinking cases (Exhaustive, ShrinkingMode.Off)
   // stay quiet. This lays the groundwork for replay (see #3076 follow-up).
   val shrinkPaths = results.map { it.path }
   if (shrinkPaths.any { it.isNotEmpty() }) {
      sb.append("Shrink paths: $shrinkPaths\n")
   }
   sb.append("\n")

   // the cause we use in the final result is the result of the last shrinking step, otherwise we use the original
   val finalCause = results.fold(cause) { t, result -> result.cause ?: t }

   // don't bother to include the exception type if it's AssertionError
   val causedBy = when (finalCause::class.simpleName) {
      "AssertionError" -> "Caused by: ${finalCause.message?.trim()}"
      else -> "Caused by ${finalCause::class.simpleName}: ${finalCause.message?.trim()}"
   }
   sb.append(causedBy)
   return sb.toString()
}
