package io.kotest.property.arbitrary

import io.kotest.property.Arb
import io.kotest.property.Gen
import io.kotest.property.Shrinker
import io.kotest.property.arbitrary.numbers.IntClassifier
import kotlin.math.abs
import kotlin.random.nextInt
import kotlin.random.nextUInt

class IntShrinker(val range: IntRange) : Shrinker<Int> {
   override fun shrink(value: Int): List<Int> = when (value) {
      0 -> emptyList()
      1, -1 -> listOf(0).filter { it in range }
      else -> {
         // value * 2 overflows for large magnitudes, so compute 2/3 via quotient/remainder
         val a = intArrayOf(0, 1, -1, abs(value), value / 3, value / 2, value / 3 * 2 + value % 3 * 2 / 3)
         // Only include value-1..value-5 when the subtraction is safe AND yields a positive
         // number. The previous `(1..5).map { value - it }.filter { it > 0 }` underflowed for
         // values near Int.MIN_VALUE, wrapping into the positive Int.MAX_VALUE range, and the
         // `> 0` filter then surfaced those wrapped values as bogus shrink candidates.
         val b = (1..5).mapNotNull { i -> if (value > i) value - i else null }.reversed()
         (a + b).distinct().filterNot { it == value }.filter { it in range }
      }
   }
}

/**
 * Returns an [Arb] that produces [Int]s from [min] to [max] (inclusive).
 *
 * The edge cases are [min], -1, 0, 1 and [max] where -1, 0, and 1 are only included if they
 * are inside the given range.
 *
 * Min defaults to [Int.MIN_VALUE] and max defaults to [Int.MAX_VALUE].
 */
fun Arb.Companion.int(min: Int = Int.MIN_VALUE, max: Int = Int.MAX_VALUE) = int(min..max)

/**
 * Returns an [Arb] that produces [Int]s in [range].
 *
 * The edge cases are [IntRange.first], -1, 0, 1 and [IntRange.last] where -1, 0, and 1 are only
 * included if they are inside the given range.
 *
 * The range defaults to [Int.MIN_VALUE] to [Int.MAX_VALUE].
 */
fun Arb.Companion.int(range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE): Arb<Int> {
   val edgeCases = intArrayOf(range.first, -1, 0, 1, range.last).filter { it in range }.distinct()
   return ArbitraryBuilder.create { it.random.nextInt(range) }
      .withEdgecases(edgeCases)
      .withShrinker(IntShrinker(range))
      .withClassifier(IntClassifier(range))
      .build()
}

/**
 * Returns an [Arb] that produces positive [Int]s from 1 to [max] (inclusive).
 * The edge cases are 1 and [max].
 *
 * Max defaults to [Int.MAX_VALUE]
 */
fun Arb.Companion.positiveInt(max: Int = Int.MAX_VALUE) = int(1, max)

/**
 * Returns an [Arb] that produces non-negative [Int]s from 0 to [max] (inclusive).
 * The edge cases are 0, 1 and [max].
 *
 * Max defaults to [Int.MAX_VALUE]
 */
fun Arb.Companion.nonNegativeInt(max: Int = Int.MAX_VALUE) = int(0, max)

/**
 * Returns an [Arb] that produces negative [Int]s from [min] to -1 (inclusive).
 * The edge cases are [min] and -1.
 */
fun Arb.Companion.negativeInt(min: Int = Int.MIN_VALUE) = int(min, -1)

/**
 * Returns an [Arb] that produces non-positive [Int]s from [min] to 0 (inclusive).
 * The edge cases are [min], -1 and 0.
 */
fun Arb.Companion.nonPositiveInt(min: Int = Int.MIN_VALUE) = int(min, 0)

/**
 * Returns an [Arb] that produces [IntArray]s where [length] produces the length of the arrays and
 * [content] produces the content of the arrays.
 */
fun Arb.Companion.intArray(length: Gen<Int>, content: Arb<Int>): Arb<IntArray> =
   toPrimitiveArray(length, content, Collection<Int>::toIntArray)

class UIntShrinker(val range: UIntRange) : Shrinker<UInt> {
   override fun shrink(value: UInt): List<UInt> = when (value) {
      0u -> emptyList()
      1u -> listOf(0u).filter { it in range }
      else -> {
         val a = listOf(0u, 1u, value / 3u, value / 2u, value / 3u * 2u + value % 3u * 2u / 3u)
         // Only include value-1..value-5 when the subtraction is safe. UInt subtraction
         // underflows silently for small values (e.g. 2u - 5u wraps to UInt.MAX_VALUE - 2),
         // which then survived the `> 0u` filter and ended up as bogus shrink candidates.
         val b = (1u..5u).mapNotNull { i -> if (value > i) value - i else null }.reversed()
         (a + b).distinct().filterNot { it == value }.filter { it in range }
      }
   }
}

/**
 * Returns an [Arb] that produces [UInt]s from [min] to [max] (inclusive).
 * The edge cases are [min], 1 and [max] where 1 is included only if it is in the provided range.
 */
fun Arb.Companion.uInt(min: UInt = UInt.MIN_VALUE, max: UInt = UInt.MAX_VALUE) = uInt(min..max)

/**
 * Returns an [Arb] that produces [UInt]s in range.
 * The edge cases are [UIntRange.first], 1 and [UIntRange.last] where 1 is included only
 * if it is in the provided range.
 */
fun Arb.Companion.uInt(range: UIntRange = UInt.MIN_VALUE..UInt.MAX_VALUE): Arb<UInt> {
   val edges = listOf(range.first, 1u, range.last).filter { it in range }.distinct()
   return arbitrary(edges, UIntShrinker(range)) { it.random.nextUInt(range) }
}

/**
 * Returns an [Arb] that produces [UIntArray]s where [length] produces the length of the arrays and
 * [content] produces the content of the arrays.
 */
@ExperimentalUnsignedTypes
fun Arb.Companion.uIntArray(length: Gen<Int>, content: Arb<UInt>): Arb<UIntArray> =
   toPrimitiveArray(length, content, Collection<UInt>::toUIntArray)
