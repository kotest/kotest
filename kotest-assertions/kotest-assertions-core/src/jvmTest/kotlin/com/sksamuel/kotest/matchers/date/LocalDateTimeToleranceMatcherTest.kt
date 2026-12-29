package com.sksamuel.kotest.matchers.date

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.WordSpec
import io.kotest.matchers.date.and
import io.kotest.matchers.date.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.LocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LocalDateTimeToleranceMatcherTest : WordSpec() {
   init {
      "shouldBe" should {
         "compare near the start of the date range without overflowing the lower bound" {
            val outside = LocalDateTime.MIN.plusSeconds(2)
            LocalDateTime.MIN shouldBe (LocalDateTime.MIN plusOrMinus 1.seconds)
            shouldThrow<AssertionError> {
               outside shouldBe (LocalDateTime.MIN plusOrMinus 1.seconds)
            }.message shouldBe "$outside should be equal to ${LocalDateTime.MIN} plusOrMinus 1s"
         }

         "compare near the end of the date range without overflowing the upper bound" {
            val outside = LocalDateTime.MAX.minusSeconds(2)
            LocalDateTime.MAX shouldBe (LocalDateTime.MAX plusOrMinus 1.seconds)
            shouldThrow<AssertionError> {
               outside shouldBe (LocalDateTime.MAX plusOrMinus 1.seconds)
            }.message shouldBe "$outside should be equal to ${LocalDateTime.MAX} plusOrMinus 1s"
         }

         "keep tolerances larger than Long.MAX_VALUE nanoseconds" {
            val expected = LocalDateTime.parse("2000-01-01T00:00:00")
            val boundary = expected.plusSeconds(10_000_000_000)
            val tolerance = 10_000_000_000.seconds
            boundary shouldBe (expected plusOrMinus tolerance)
            boundary.plusNanos(1) shouldNotBe (expected plusOrMinus tolerance)
            boundary.plusNanos(1) shouldBe (expected plusOrMinus Duration.INFINITE)
         }

         "mismatch below lower bound" {
            shouldThrowAny {
               LocalDateTime.of(2023, 11, 14, 0, 59) shouldBe
                  (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
            }.message shouldBe "2023-11-14T00:59 should be equal to 2023-11-14T01:30 with tolerance 30m (between 2023-11-14T01:00 and 2023-11-14T02:00)"
         }

         "match exactly on lower bound" {
            LocalDateTime.of(2023, 11, 14, 1, 1) shouldBe
               (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus 30.minutes)
         }

         "match inside tolerance interval" {
            LocalDateTime.of(2023, 11, 14, 1, 2) shouldBe
               (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
         }

         "match exactly on upper bound" {
            LocalDateTime.of(2023, 11, 14, 2, 1) shouldBe
               (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus 30.minutes)
         }

         "mismatch above upper bound" {
            shouldThrowAny {
               LocalDateTime.of(2023, 11, 14, 2, 1) shouldBe
                  (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
            }.message shouldBe "2023-11-14T02:01 should be equal to 2023-11-14T01:30 with tolerance 30m (between 2023-11-14T01:00 and 2023-11-14T02:00)"
         }

         "handle negative duration" {
            LocalDateTime.of(2023, 11, 14, 2, 1) shouldBe
               (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus (-30.minutes))
         }

         "handle duration with multiple components" {
            LocalDateTime.of(2023, 11, 14, 1, 29, 30) shouldBe
               (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus (1.minutes and 30.seconds))
         }
      }

      "shouldNot" should {
         "describe an infinite tolerance without computing bounds" {
            shouldThrow<AssertionError> {
               LocalDateTime.MIN shouldNotBe (LocalDateTime.MAX plusOrMinus Duration.INFINITE)
            }.message shouldBe "${LocalDateTime.MIN} should not be equal to ${LocalDateTime.MAX} plusOrMinus Infinity"
         }

         "match below lower bound" {
            LocalDateTime.of(2023, 11, 14, 0, 59) shouldNotBe
               (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
         }

         "mismatch exactly on lower bound" {
            shouldThrowAny {
               LocalDateTime.of(2023, 11, 14, 1, 1) shouldNotBe
                  (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus 30.minutes)
            }.message shouldBe "2023-11-14T01:01 should not be equal to 2023-11-14T01:31 with tolerance 30m (not between 2023-11-14T01:01 and 2023-11-14T02:01)"
         }

         "mismatch inside tolerance interval" {
            shouldThrowAny {
               LocalDateTime.of(2023, 11, 14, 1, 2) shouldNotBe
                  (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
            }.message shouldBe "2023-11-14T01:02 should not be equal to 2023-11-14T01:30 with tolerance 30m (not between 2023-11-14T01:00 and 2023-11-14T02:00)"
         }

         "mismatch exactly on upper bound" {
            shouldThrowAny {
               LocalDateTime.of(2023, 11, 14, 2, 1) shouldNotBe
                  (LocalDateTime.of(2023, 11, 14, 1, 31) plusOrMinus 30.minutes)
            }.message shouldBe "2023-11-14T02:01 should not be equal to 2023-11-14T01:31 with tolerance 30m (not between 2023-11-14T01:01 and 2023-11-14T02:01)"
         }

         "match above upper bound" {
            LocalDateTime.of(2023, 11, 14, 2, 1) shouldNotBe
               (LocalDateTime.of(2023, 11, 14, 1, 30) plusOrMinus 30.minutes)
         }
      }
   }
}
