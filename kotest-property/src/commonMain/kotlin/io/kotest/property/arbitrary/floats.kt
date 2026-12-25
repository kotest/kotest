package io.kotest.property.arbitrary

import io.kotest.property.Arb
import io.kotest.property.Gen
import io.kotest.property.Shrinker
import kotlin.math.absoluteValue

private val numericEdgeCases = listOf(-1.0F, -Float.MIN_VALUE, -0.0F, 0.0F, Float.MIN_VALUE, 1.0F)

object FloatShrinker : Shrinker<Float> {
   override fun shrink(value: Float): List<Float> =
      if (value == 0f || !value.isFinite() || value.absoluteValue < 10 * Float.MIN_VALUE)
         emptyList()
      else
         listOfNotNull(DoubleShrinker.shrink(value.toString())?.toFloat())
}

/**
 * Returns an [Arb] that produces [Float]s from [min] to [max] (inclusive).
 * The edge cases are [min], -1.0, -[Float.MIN_VALUE], -0.0, 0.0, [Float.MIN_VALUE], 1.0 and [max]
 * which are only included if they are in the provided range.
 * The non-finite edge cases are [Float.NEGATIVE_INFINITY], [Float.POSITIVE_INFINITY] and [Float.NaN].
 * The two infinities are only included if they are in the provided range. [Float.NaN] is included
 * whenever the includeNaNs flag is true, regardless of the range (NaN is never "in" a range).
 *
 * @see numericFloat to only produce numeric [Float]s
 */
fun Arb.Companion.float(min: Float = -Float.MAX_VALUE, max: Float = Float.MAX_VALUE, includeNaNs: Boolean = true): Arb<Float> = float(min..max, includeNaNs)

/**
 * Returns an [Arb] that produces [Float]s in [range].
 * The numeric edge cases are [ClosedFloatingPointRange.start], -1.0, -[Float.MIN_VALUE], -0.0,
 * 0.0, [Float.MIN_VALUE], 1.0 and [ClosedFloatingPointRange.endInclusive]
 * which are only included if they are in the provided range.
 * The non-finite edge cases are [Float.NEGATIVE_INFINITY], [Float.POSITIVE_INFINITY] and [Float.NaN].
 * The two infinities are only included if they are in the provided range. [Float.NaN] is included
 * whenever the includeNaNs flag is true, regardless of the range (NaN is never "in" a range).
 */
fun Arb.Companion.float(range: ClosedFloatingPointRange<Float> = -Float.MAX_VALUE..Float.MAX_VALUE, includeNaNs: Boolean = true): Arb<Float> =
   arbitrary(
      (numericEdgeCases.filter { it in range } + listOf(range.start, range.endInclusive)).distinct() + getNonFiniteEdgeCases(range, includeNaNs),
      floatShrinker(range)
   ) {
      if (range.start == range.endInclusive) range.start
      // nextDouble returns NaN or a constant when a bound is infinite, so sample between the finite bounds
      else it.random.nextDouble(
         range.start.coerceAtLeast(-Float.MAX_VALUE).toDouble(),
         range.endInclusive.coerceAtMost(Float.MAX_VALUE).toDouble()
      ).toFloat()
   }

/**
 * Returns an [Arb] that produces positive [Float]s from [Float.MIN_VALUE] to [max] (inclusive).
 * The numeric edge cases are [Float.MIN_VALUE], 1.0, and [max] which are only included if they are in the provided range.
 * The non-finite edge cases are [Float.POSITIVE_INFINITY] (only if it is in the provided range)
 * and [Float.NaN] (whenever the includeNaNs flag is true).
 */
fun Arb.Companion.positiveFloat(includeNaNs: Boolean = true): Arb<Float> = float(Float.MIN_VALUE, Float.MAX_VALUE, includeNaNs)

/**
 * Returns an [Arb] that produces negative [Float]s from [min] to -[Float.MIN_VALUE] (inclusive).
 * The numeric edge cases are [min], -1.0 and -[Float.MIN_VALUE] which are only included if they are in the provided range.
 * The non-finite edge cases are [Float.NEGATIVE_INFINITY] (only if it is in the provided range)
 * and [Float.NaN] (whenever the includeNaNs flag is true).
 */
fun Arb.Companion.negativeFloat(includeNaNs: Boolean = true): Arb<Float> = float(-Float.MAX_VALUE, -Float.MIN_VALUE, includeNaNs)

/**
 * Returns an [Arb] that produces numeric [Float]s from [min] to [max] (inclusive).
 * The edge cases are [min], -1.0, -[Float.MIN_VALUE], -0.0, 0.0, [Float.MIN_VALUE], 1.0 and [max] which are only
 * included if they are in the provided range.
 *
 * @see float to also have non numeric [Float]s as edge cases.
 */
fun Arb.Companion.numericFloat(
   min: Float = -Float.MAX_VALUE,
   max: Float = Float.MAX_VALUE
): Arb<Float> = arbitrary((numericEdgeCases.filter { it in min..max } + listOf(min, max)).distinct(), floatShrinker(min..max)) {
   if (min == max) min else it.random.nextDouble(min.toDouble(), max.toDouble()).toFloat()
}

/**
 * Returns an [Arb] that produces [FloatArray]s where [length] produces the length of the arrays and
 * [content] produces the content of the arrays.
 */
fun Arb.Companion.floatArray(length: Gen<Int>, content: Arb<Float>): Arb<FloatArray> =
   toPrimitiveArray(length, content, Collection<Float>::toFloatArray)

/**
 * [FloatShrinker] limited to [range], so shrinking never reports a value the generator could not produce.
 */
private fun floatShrinker(range: ClosedFloatingPointRange<Float>): Shrinker<Float> =
   Shrinker { value -> FloatShrinker.shrink(value).filter { it in range } }

private fun getNonFiniteEdgeCases(range: ClosedFloatingPointRange<Float>, includeNaNs: Boolean) : List<Float> {
   return if (includeNaNs) {
      buildList {
         add(Float.NaN)
         if (range.start == Float.NEGATIVE_INFINITY) add(Float.NEGATIVE_INFINITY)
         if (range.endInclusive == Float.POSITIVE_INFINITY) add(Float.POSITIVE_INFINITY)
      }
   } else emptyList()
}
