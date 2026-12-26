package com.sksamuel.kotest.matchers.bigdecimal

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.bigdecimal.plusOrMinus
import io.kotest.matchers.doubles.percent
import io.kotest.matchers.bigdecimal.shouldBeWithinPercentageOf
import io.kotest.matchers.bigdecimal.shouldNotBeWithinPercentageOf
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bigDecimal
import io.kotest.property.checkAll
import java.math.BigDecimal

class BigDecimalToleranceTest : FunSpec({

   test("double with tolerance should include tolerance in error message") {
      shouldThrowAny {
         BigDecimal("1.0") shouldBe (BigDecimal("1.5") plusOrMinus BigDecimal("0.4"))
      }.message shouldBe "1.0 should be equal to 1.5 within tolerance of 0.4 (lowest acceptable value is 1.1; highest acceptable value is 1.9)"
   }

   test("Allow for percentage tolerance") {
      BigDecimal("1.5") shouldBe (BigDecimal("1.0") plusOrMinus 50.percent)
      BigDecimal("1.5") shouldNotBe (BigDecimal("2.0") plusOrMinus 10.percent)

      BigDecimal("-1.5") shouldBe (BigDecimal("-1.0") plusOrMinus 50.percent)
      BigDecimal("-1.5") shouldNotBe (BigDecimal("-2.0") plusOrMinus 10.percent)
   }

   test("A percentage tolerance does not depend on the scale of the expected value") {
      BigDecimal("1.05") shouldBe (BigDecimal("1") plusOrMinus 10.percent)
      BigDecimal("0.95") shouldBe (BigDecimal("1") plusOrMinus 10.percent)
      BigDecimal("1.11") shouldNotBe (BigDecimal("1") plusOrMinus 10.percent)
      BigDecimal("10.605") shouldBe (BigDecimal("10.5") plusOrMinus 1.percent)
      BigDecimal("1.9") shouldNotBe (BigDecimal("1") plusOrMinus 60.percent)
   }

   test("A fractional percentage tolerance includes its exact boundaries") {
      BigDecimal("1.003") shouldBe (BigDecimal("1") plusOrMinus 0.3.percent)
      BigDecimal("0.997") shouldBe (BigDecimal("1") plusOrMinus 0.3.percent)
      BigDecimal("1.004") shouldNotBe (BigDecimal("1") plusOrMinus 0.3.percent)
      BigDecimal("10.5315") shouldBe (BigDecimal("10.5") plusOrMinus 0.3.percent)
   }

   context("Percentage") {

      test("Match equal numbers") {
         checkAll(Arb.bigDecimal(), Arb.bigDecimal(BigDecimal("0.00001"), BigDecimal("5.0"))) { value, percentage ->
            value.shouldBeWithinPercentageOf(value, percentage)
         }
      }

      test("A percentage does not depend on its own scale") {
         BigDecimal("105").shouldBeWithinPercentageOf(BigDecimal("100"), BigDecimal("10"))
         BigDecimal("95").shouldBeWithinPercentageOf(BigDecimal("100"), BigDecimal("10"))
         BigDecimal("111").shouldNotBeWithinPercentageOf(BigDecimal("100"), BigDecimal("10"))
         BigDecimal("100.05").shouldBeWithinPercentageOf(BigDecimal("100"), BigDecimal("0.05"))
         BigDecimal("190").shouldNotBeWithinPercentageOf(BigDecimal("100"), BigDecimal("60"))
      }

      test("Refuse negative percentage") {
         shouldThrow<IllegalArgumentException> {
            BigDecimal("1.0").shouldBeWithinPercentageOf(BigDecimal("1.0"), BigDecimal("-0.1"))
         }
      }

      test("Match close enough numbers") {
         checkAll(Arb.bigDecimal(), Arb.bigDecimal(BigDecimal("0.00001"), BigDecimal("5.0"))) { value, percentage ->
            val delta = value.times(percentage.movePointLeft(2))
            (value + delta).shouldBeWithinPercentageOf(value, percentage)
            (value - delta).shouldBeWithinPercentageOf(value, percentage)
         }
      }
   }
})

