package io.kotest.matchers.ranges

import io.kotest.assertions.print.print
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.should
import io.kotest.matchers.shouldNot

/**
 * Verifies that this [ClosedRange] intersects with another [ClosedRange].
 *
 * Assertion to check that this [ClosedRange] intersects with another [ClosedRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> ClosedRange<T>.shouldIntersect(range: ClosedRange<T>): ClosedRange<T> {
   this.toNonEmptyRange() should intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [OpenEndRange] intersects with a [ClosedRange].
 *
 * Assertion to check that this [OpenEndRange] intersects with a [ClosedRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> OpenEndRange<T>.shouldIntersect(range: ClosedRange<T>): OpenEndRange<T> {
   this.toNonEmptyRange() should intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [ClosedRange] intersects with an [OpenEndRange].
 *
 * Assertion to check that this [ClosedRange] intersects with an [OpenEndRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> ClosedRange<T>.shouldIntersect(range: OpenEndRange<T>): ClosedRange<T> {
   this.toNonEmptyRange() should intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [OpenEndRange] intersects with another [OpenEndRange].
 *
 * Assertion to check that this [OpenEndRange] intersects with another [OpenEndRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> OpenEndRange<T>.shouldIntersect(range: OpenEndRange<T>): OpenEndRange<T> {
   this.toNonEmptyRange() should intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [ClosedRange] does not intersect with another [ClosedRange].
 *
 * Assertion to check that this [ClosedRange] does not intersect with another [ClosedRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldNotIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> ClosedRange<T>.shouldNotIntersect(range: ClosedRange<T>): ClosedRange<T> {
   this.toNonEmptyRange() shouldNot intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [ClosedRange] does not intersect with an [OpenEndRange].
 *
 * Assertion to check that this [ClosedRange] does not intersect with an [OpenEndRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldNotIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> ClosedRange<T>.shouldNotIntersect(range: OpenEndRange<T>): ClosedRange<T> {
   this.toNonEmptyRange() shouldNot intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [OpenEndRange] does not intersect with a [ClosedRange].
 *
 * Assertion to check that this [OpenEndRange] does not intersect with a [ClosedRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldNotIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> OpenEndRange<T>.shouldNotIntersect(range: ClosedRange<T>): OpenEndRange<T> {
   this.toNonEmptyRange() shouldNot intersect(range.toNonEmptyRange())
   return this
}

/**
 * Verifies that this [OpenEndRange] does not intersect with another [OpenEndRange].
 *
 * Assertion to check that this [OpenEndRange] does not intersect with another [OpenEndRange].
 *
 * An empty range will always fail.
 *
 * @see [shouldNotIntersect]
 * @see [intersect]
 */
infix fun <T : Comparable<T>> OpenEndRange<T>.shouldNotIntersect(range: OpenEndRange<T>): OpenEndRange<T> {
   this.toNonEmptyRange() shouldNot intersect(range.toNonEmptyRange())
   return this
}

/**
 *  Matcher that verifies that this [range] intersects with another [range]
 *
 * Assertion to check that this [range] intersects with another [range].
 *
 * An empty range will always fail.
 */
internal fun <T : Comparable<T>> intersect(range: Range<T>) = object : Matcher<Range<T>> {
   override fun test(value: Range<T>): MatcherResult {
      if (range.isEmpty()) throw AssertionError("Asserting content on empty range. Use Iterable.shouldBeEmpty() instead.")

      val match = value.intersect(range)

      return MatcherResult(
         match == IntersectResult.INTERSECT,
         { "Range ${value.print().value} should intersect ${range.print().value}, but doesn't, it was ${match.description}" },
         { "Range ${value.print().value} should not intersect ${range.print().value}, but does" }
      )
   }
}

// An empty receiver would otherwise intersect any range, and an empty ClosedRange such as 3..1 can not be
// built as a Range at all
private fun <T : Comparable<T>> ClosedRange<T>.toNonEmptyRange(): Range<T> {
   if (isEmpty()) throw AssertionError("Asserting content on empty range. Use Iterable.shouldBeEmpty() instead.")
   return Range.ofClosedRange(this)
}

private fun <T : Comparable<T>> OpenEndRange<T>.toNonEmptyRange(): Range<T> {
   if (isEmpty()) throw AssertionError("Asserting content on empty range. Use Iterable.shouldBeEmpty() instead.")
   return Range.ofOpenEndRange(this)
}
