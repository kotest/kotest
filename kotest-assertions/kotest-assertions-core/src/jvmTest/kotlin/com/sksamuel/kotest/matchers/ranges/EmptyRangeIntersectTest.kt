package com.sksamuel.kotest.matchers.ranges

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.WordSpec
import io.kotest.matchers.ranges.shouldIntersect
import io.kotest.matchers.ranges.shouldNotIntersect
import io.kotest.matchers.shouldBe

class EmptyRangeIntersectTest : WordSpec() {
   private val emptyRangeMessage = "Asserting content on empty range. Use Iterable.shouldBeEmpty() instead."
   private val oneThree: ClosedRange<Int> = 1..3
   private val oneUntilThree: OpenEndRange<Int> = 1..<3
   private val emptyClosed: ClosedRange<Int> = 3..1
   private val emptyOpenEnd: OpenEndRange<Int> = 2..<2

   init {
      "an empty receiver" should {
         "fail shouldIntersect" {
            shouldThrow<AssertionError> { emptyOpenEnd shouldIntersect oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEnd shouldIntersect oneUntilThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldIntersect oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldIntersect oneUntilThree }.message shouldBe emptyRangeMessage
         }

         "fail shouldNotIntersect" {
            shouldThrow<AssertionError> { emptyOpenEnd shouldNotIntersect oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEnd shouldNotIntersect oneUntilThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldNotIntersect oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldNotIntersect oneUntilThree }.message shouldBe emptyRangeMessage
         }
      }

      "an empty closed range argument" should {
         "fail shouldIntersect" {
            shouldThrow<AssertionError> { oneThree shouldIntersect emptyClosed }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { oneUntilThree shouldIntersect emptyClosed }.message shouldBe emptyRangeMessage
         }

         "fail shouldNotIntersect" {
            shouldThrow<AssertionError> { oneThree shouldNotIntersect emptyClosed }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { oneUntilThree shouldNotIntersect emptyClosed }.message shouldBe emptyRangeMessage
         }
      }
   }
}
