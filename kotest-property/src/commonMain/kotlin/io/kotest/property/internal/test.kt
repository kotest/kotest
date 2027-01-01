@file:OptIn(ExperimentalKotest::class)
@file:Suppress("RETURN_VALUE_NOT_USED")

package io.kotest.property.internal

import io.kotest.assertions.print.print
import io.kotest.common.ExperimentalKotest
import io.kotest.common.stacktrace.stacktraces
import io.kotest.engine.IterationSkippedException
import io.kotest.property.AfterPropertyContextElement
import io.kotest.property.BeforePropertyContextElement
import io.kotest.property.Classifier
import io.kotest.property.PropTestConfig
import io.kotest.property.PropTestListener
import io.kotest.property.PropertyContext
import io.kotest.property.RandomSource
import io.kotest.property.seed.PropertySeeds
import io.kotest.property.seed.writeFailedSeed
import io.kotest.property.statistics.outputStatistics
import kotlinx.coroutines.currentCoroutineContext

/**
 * Performs a property test for a single set of values, tracking the min success and max failure rates.
 *
 * Will perform shrinking and throw when the property test is deemed to have failed.
 *
 * If a [Classifier] is provided, will classify each value.
 *
 * If registered, will invoke [io.kotest.property.lifecycle.beforeProperty] and
 * [io.kotest.property.lifecycle.afterProperty] lifecycle methods.
 *
 * Invokes the [PropTestConfig.listeners] around the evaluation, and completes them before any shrinking starts.
 */
internal suspend fun test(
   context: PropertyContext,
   config: PropTestConfig,
   shrinkfn: suspend () -> List<ShrinkResult<Any?>>,
   inputs: List<Any?>,
   classifiers: List<Classifier<out Any?>?>,
   seeds: PropertySeeds,
   contextualSeed: Long,
   testFn: suspend () -> Any,
) {
   require(inputs.size == classifiers.size)
   context.markEvaluation()
   context.setupContextual(RandomSource.seeded(contextualSeed))
   if (context.evals() >= config.skipTo) {
      config.listeners.forEach { it.beforeTest() }
      val error = try {

         inputs.indices.forEach { k ->
            val classifier = classifiers[k]
            if (classifier != null) {
               @Suppress("UNCHECKED_CAST")
               classifier as Classifier<Any?>
               val value = inputs[k]
               val label = classifier.classify(value)
               @Suppress("DEPRECATION")
               if (label != null) context.classify(k, label)
            }
         }

         currentCoroutineContext()[BeforePropertyContextElement]?.before?.invoke()
         testFn()
         context.markSuccess()
         currentCoroutineContext()[AfterPropertyContextElement]?.after?.invoke()
         null
      } catch (_: IterationSkippedException) {
         // we don't mark failed assumptions as errors
         null
      } catch (e: Throwable) {
         e
      }
      // each shrink run is bracketed by the listeners too, so this iteration must be finished first
      if (error == null) {
         config.listeners.forEach { it.afterTest() }
      } else {
         config.listeners.afterTestAfterFailure(error)
         // we track any throwables and try to shrink them
         context.markFailure()
         outputStatistics(context, inputs.size, false)
         handleException(context, shrinkfn, inputs, seeds, error, config)
      }
   } else {
      printSkippedMessage(context, inputs)
   }
}

/**
 * Calls [PropTestListener.afterTest] on each listener after [error] failed the property. A listener whose
 * [PropTestListener.afterTest] throws does not hide [error]: its exception is added to [error] as suppressed,
 * and the remaining listeners still run.
 */
internal suspend fun List<PropTestListener>.afterTestAfterFailure(error: Throwable) {
   forEach {
      try {
         it.afterTest()
      } catch (t: Throwable) {
         error.addSuppressed(t)
      }
   }
}

internal suspend fun handleException(
   context: PropertyContext,
   shrinkfn: suspend () -> List<ShrinkResult<Any?>>,
   inputs: List<Any?>,
   seeds: PropertySeeds,
   e: Throwable,
   config: PropTestConfig
) {
   // only a global seed is saved: a saved seed is read back as the global seed, and an explicit seed is in the test
   seeds.globalSeed?.let { writeFailedSeed(it) }
   if (config.maxFailure == 0) {
      printFailureMessage(context, inputs, e)
      throwPropertyTestAssertionError(shrinkfn(), e, context.attempts(), seeds.derivedSeed, seeds.globalSeed, config.outputHexForUnprintableChars)
   } else if (context.failures() > config.maxFailure) {
      val error = buildMaxFailureErrorMessage(context, config, inputs)
      throwPropertyTestAssertionError(shrinkfn(), AssertionError(error), context.attempts(), seeds.derivedSeed, seeds.globalSeed, config.outputHexForUnprintableChars)
   }
}

fun printFailureMessage(
   context: PropertyContext,
   inputs: List<Any?>,
   e: Throwable,
) {
   println(
      buildString {
         appendLine("Property test failed for inputs\n")
         appendInputs(context, inputs)
         appendLine()
         val cause = stacktraces.root(e)
         when (val stack = stacktraces.throwableLocation(cause, 4)) {
            null -> appendLine("Caused by $e")
            else -> {
               appendLine("Caused by $e at")
               stack.forEach { appendLine("\t$it") }
            }
         }
         appendLine()
      }
   )
}

private fun printSkippedMessage(
   context: PropertyContext,
   inputs: List<Any?>
) {
   println(
      buildString {
         appendLine("Property test skipped for inputs\n")
         appendInputs(context, inputs)
      }
   )
}

private fun StringBuilder.appendInputs(context: PropertyContext, inputs: List<Any?>) {
   iterator {
      inputs.forEach { input ->
         yield(input.print().value)
      }
      context.generatedSamples().forEach { sample ->
         yield("${sample.value.print().value} (generated within property context)")
      }
   }.withIndex().forEach { (index, input) ->
      appendLine("$index) $input")
   }
}

private fun buildMaxFailureErrorMessage(
   context: PropertyContext,
   config: PropTestConfig,
   inputs: List<Any?>,
): String {
   return buildString {
      appendLine("Property failed ${context.failures()} times (maxFailure rate was ${config.maxFailure})")
      appendLine("Last error was caused by args:")
      inputs.withIndex().forEach { (index, value) ->
         appendLine("  $index) ${value.print().value}")
      }
   }
}
