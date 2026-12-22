package io.kotest.assertions.json.schema

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class IntegerLongOrNullTest : FunSpec(
   {
      context("plain integer literals") {
         test("zero") {
            integerLongOrNull("0") shouldBe 0L
         }

         test("positive") {
            integerLongOrNull("42") shouldBe 42L
         }

         test("negative") {
            integerLongOrNull("-3") shouldBe -3L
         }

         test("leading zeros") {
            integerLongOrNull("007") shouldBe 7L
         }

         test("long max") {
            integerLongOrNull("9223372036854775807") shouldBe Long.MAX_VALUE
         }

         test("long min") {
            integerLongOrNull("-9223372036854775808") shouldBe Long.MIN_VALUE
         }

         test("above long max") {
            integerLongOrNull("9223372036854775808") shouldBe null
         }

         test("below long min") {
            integerLongOrNull("-9223372036854775809") shouldBe null
         }
      }

      context("exponent notation") {
         test("integral exponent") {
            integerLongOrNull("1e5") shouldBe 100000L
         }

         test("negative mantissa") {
            integerLongOrNull("-15e1") shouldBe -150L
         }

         test("negative exponent with integral result") {
            integerLongOrNull("10e-1") shouldBe 1L
         }

         test("non-integral result") {
            integerLongOrNull("15e-1") shouldBe null
         }

         test("tiny value") {
            integerLongOrNull("1e-5") shouldBe null
         }

         test("within long range") {
            integerLongOrNull("1e18") shouldBe 1_000_000_000_000_000_000L
         }

         test("above long range") {
            integerLongOrNull("1e19") shouldBe null
         }

         test("overflowing to infinity") {
            integerLongOrNull("1e999") shouldBe null
         }
      }

      context("fractional text") {
         test("integral double with dot") {
            integerLongOrNull("1.0") shouldBe null
         }

         test("fractional value") {
            integerLongOrNull("5.2") shouldBe null
         }
      }

      context("not numbers") {
         test("empty") {
            integerLongOrNull("") shouldBe null
         }

         test("letters") {
            integerLongOrNull("abc") shouldBe null
         }

         test("hex") {
            integerLongOrNull("0x10") shouldBe null
         }

         test("whitespace") {
            // Lenient: content always comes from a parsed JSON number token, and
            // the double fallback accepts surrounding whitespace.
            integerLongOrNull(" 42") shouldBe 42L
         }

         test("plus sign") {
            integerLongOrNull("+5") shouldBe 5L
         }
      }
   }
)
