package com.sksamuel.kotest.matchers.ranges

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.WordSpec
import io.kotest.matchers.ranges.shouldBeWithin
import io.kotest.matchers.ranges.shouldNotBeWithin
import io.kotest.matchers.shouldBe

class EmptyRangeWithinTest : WordSpec() {
   private val emptyRangeMessage = "Asserting content on empty range. Use Iterable.shouldBeEmpty() instead."
   private val oneThree: ClosedRange<Int> = 1..3
   private val oneUntilFour: OpenEndRange<Int> = 1..<4
   private val oneThreeLong: ClosedRange<Long> = 1L..3L
   private val emptyClosed: ClosedRange<Int> = 3..1
   private val emptyOpenEnd: OpenEndRange<Int> = 2..<2
   private val emptyOpenEndLong: OpenEndRange<Long> = 2L..<2L
   private val emptyOpenEndDouble: OpenEndRange<Double> = 2.0..<2.0

   init {
      "an empty receiver" should {
         "fail shouldBeWithin" {
            shouldThrow<AssertionError> { emptyOpenEnd shouldBeWithin oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEndLong shouldBeWithin oneThreeLong }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEndDouble shouldBeWithin 1.0..3.0 }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEnd shouldBeWithin oneUntilFour }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldBeWithin oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldBeWithin oneUntilFour }.message shouldBe emptyRangeMessage
         }

         "fail shouldNotBeWithin" {
            shouldThrow<AssertionError> { emptyOpenEnd shouldNotBeWithin oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEndLong shouldNotBeWithin oneThreeLong }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEndDouble shouldNotBeWithin 1.0..3.0 }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyOpenEnd shouldNotBeWithin oneUntilFour }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldNotBeWithin oneThree }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { emptyClosed shouldNotBeWithin oneUntilFour }.message shouldBe emptyRangeMessage
         }
      }

      "an empty closed range argument" should {
         "fail shouldBeWithin" {
            shouldThrow<AssertionError> { oneThree shouldBeWithin emptyClosed }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { (1.0..<2.0) shouldBeWithin (3.0..1.0) }.message shouldBe emptyRangeMessage
         }

         "fail shouldNotBeWithin" {
            shouldThrow<AssertionError> { oneThree shouldNotBeWithin emptyClosed }.message shouldBe emptyRangeMessage
            shouldThrow<AssertionError> { (1.0..<2.0) shouldNotBeWithin (3.0..1.0) }.message shouldBe emptyRangeMessage
         }
      }
   }
}
