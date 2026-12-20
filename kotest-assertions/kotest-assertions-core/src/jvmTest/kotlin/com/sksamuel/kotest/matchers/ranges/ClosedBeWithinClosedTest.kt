package com.sksamuel.kotest.matchers.ranges

import io.kotest.core.spec.style.WordSpec
import io.kotest.matchers.ranges.Range
import io.kotest.matchers.ranges.closedClosed
import io.kotest.matchers.ranges.ofOpenEndRange
import io.kotest.matchers.ranges.openClosed
import io.kotest.matchers.ranges.shouldBeWithin
import io.kotest.matchers.ranges.shouldNotBeWithin
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.forAll
import java.math.BigDecimal

class ClosedBeWithinClosedTest : WordSpec() {
   init {
      "BigDecimal ranges" should {
         "match a single value with a different scale" {
            (BigDecimal("1.0")..BigDecimal("1.0")) shouldBeWithin (BigDecimal.ONE..BigDecimal.ONE)
         }

         "match both bounds with different scales" {
            (BigDecimal("0")..BigDecimal("1.0")) shouldBeWithin (BigDecimal("0.00")..BigDecimal.ONE)
         }

         "reject a range that extends beyond the upper bound" {
            (BigDecimal("0")..BigDecimal("1.1")) shouldNotBeWithin (BigDecimal.ZERO..BigDecimal.ONE)
         }

         "be empty when the exclusive end equals the start at a different scale" {
            Range.ofOpenEndRange(BigDecimal("1.0")..<BigDecimal("1")).isEmpty() shouldBe true
         }
      }

      "should" should {
         "work" {
            forAll(
               Arb.int(1..5), Arb.int(1..5), Arb.int(1..5), Arb.int(1..5)
            ) { rangeStart, rangeLength, otherStart, otherLength ->
               val rangeEnd = rangeStart + rangeLength
               val otherEnd = otherStart + otherLength
               Range.closedClosed(rangeStart, rangeEnd).contains(
                  Range.openClosed(otherStart, otherEnd)
               ) == (rangeStart <= otherStart && otherEnd <= rangeEnd)
            }
         }
      }
   }
}
