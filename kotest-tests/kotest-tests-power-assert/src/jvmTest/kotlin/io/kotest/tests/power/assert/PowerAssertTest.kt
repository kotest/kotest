package io.kotest.tests.power.assert

import io.kotest.assertions.shouldFail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class PowerAssertTest : FunSpec() {
   init {

      test("power assert should work with basic chains") {
         val hello = "Hello"
         val world = "world!"
         val error = shouldFail {
            hello.substring(1, 3) shouldBe world.substring(1, 4)
         }
         error.message!!.trim() shouldBe """
hello.substring(1, 3) shouldBe world.substring(1, 4)
|     |                        |     |
|     |                        |     orl
|     |                        world!
|     el
Hello

expected:<orl> but was:<el>""".trim()
      }

      test("power assert should work with shouldNotBe") {
         val error = shouldFail {
            "apple".substring(1, 4) shouldNotBe "apples".substring(1, 4)
         }
         error.message!!.trim() shouldBe """
"apple".substring(1, 4) shouldNotBe "apples".substring(1, 4)
        |                                    |
        |                                    ppl
        ppl

"ppl" should not equal "ppl" """.trim()
      }

      test("power assert should work with shouldBeTrue") {
         val fruits = listOf("apple", "banana")
         val error = shouldFail {
            fruits.contains("cherry").shouldBeTrue()
         }
         error.message!!.trim() shouldBe """
fruits.contains("cherry").shouldBeTrue()
|      |
|      false
[apple, banana]

false should equal true""".trim()
      }

      test("power assert should work with shouldBeFalse") {
         val fruits = listOf("apple", "banana")
         val error = shouldFail {
            fruits.contains("apple").shouldBeFalse()
         }
         error.message!!.trim() shouldBe """
fruits.contains("apple").shouldBeFalse()
|      |
|      true
[apple, banana]

true should equal false""".trim()
      }
   }
}

data class Person(val name: String, val address: Address)
data class Address(val street: String, val city: String, val zip: String)
