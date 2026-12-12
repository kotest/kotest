package io.kotest.assertions.json

import io.kotest.assertions.shouldFail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.throwable.shouldHaveMessage

class LenientOrderArrayTest : FunSpec(
   {
      infix fun String.shouldEqualJsonIgnoringOrder(other: String) = this shouldEqualJson {
         arrayOrder = ArrayOrder.Lenient
         other
      }

      test("simple") {
         "[1, 2]" shouldEqualJsonIgnoringOrder "[2, 1]"
      }

      test("multiple copies") {
         "[1, 2, 2]" shouldEqualJsonIgnoringOrder "[2, 1, 2]"
      }

      test("duplicates in actual") {
         shouldFail {
            "[1, 2, 2]" shouldEqualJsonIgnoringOrder "[1, 2, 0]"
         }.shouldHaveMessage(
            """
               At '[2]' has extra element '2' not found (or too few) in '[1,2,0]'

               expected:<[
                 1,
                 2,
                 0
               ]> but was:<[
                 1,
                 2,
                 2
               ]>
            """.trimIndent()
         )
      }

      test("elements are paired when a lenient field match is not symmetric") {
         // {"a": 1, "b": 2} also matches {"a": 1}, so it must not use up the only match of {"a": 1}
         """[{"a": 1, "b": 2}, {"a": 1}]""" shouldEqualJson {
            arrayOrder = ArrayOrder.Lenient
            fieldComparison = FieldComparison.Lenient
            """[{"a": 1}, {"a": 1, "b": 2}]"""
         }

         shouldFail {
            """[{"a": 1, "b": 2}, {"a": 2}]""" shouldEqualJson {
               arrayOrder = ArrayOrder.Lenient
               fieldComparison = FieldComparison.Lenient
               """[{"a": 1}, {"a": 1, "b": 2}]"""
            }
         }.message shouldContain "At '[1]' has extra element"
      }

      test("elements are paired when no lenient field match is better than another") {
         // {"a": 1, "b": 2} matches {"a": 1} and {"b": 2} equally well, but only {"b": 2} leaves a match for {"a": 1, "c": 3}
         """[{"a": 1, "b": 2}, {"a": 1, "c": 3}]""" shouldEqualJson {
            arrayOrder = ArrayOrder.Lenient
            fieldComparison = FieldComparison.Lenient
            """[{"a": 1}, {"b": 2}]"""
         }
      }

      test("array with objects in different order") {
         val a = """
            {
              "someList": [
                {
                  "type": "SOME_TYPE_2"
                },
                {
                  "type": "SOME_TYPE_1"
                }
              ]
           }
         """

         val b = """
            {
              "someList": [
                {
                  "type": "SOME_TYPE_1"
                },
                {
                  "type": "SOME_TYPE_2"
                }
              ]
           }
         """

         a shouldEqualJsonIgnoringOrder b
      }

      test("array of objects - missing object") {
         val a = """
            {
              "someList": [
                {
                  "type": "SOME_TYPE_2"
                },
                {
                  "type": "SOME_TYPE_1"
                },
                {
                  "type": "SOME_TYPE_3"
                }
              ]
           }
         """

         val b = """
            {
              "someList": [
                {
                  "type": "SOME_TYPE_1"
                },
                {
                  "type": "SOME_TYPE_2"
                },
                {
                  "type": "SOME_TYPE_2"
                }
              ]
           }
         """

         shouldFail {
            a shouldEqualJsonIgnoringOrder b
         }.shouldHaveMessage(
            """
               At 'someList.[2]' has extra element '{"type": SOME_TYPE_3}' not found (or too few) in '[{"type": SOME_TYPE_1},{"type": SOME_TYPE_2},{"type": SOME_TYPE_2}]'

               expected:<{
                 "someList": [
                   {
                     "type": "SOME_TYPE_1"
                   },
                   {
                     "type": "SOME_TYPE_2"
                   },
                   {
                     "type": "SOME_TYPE_2"
                   }
                 ]
               }> but was:<{
                 "someList": [
                   {
                     "type": "SOME_TYPE_2"
                   },
                   {
                     "type": "SOME_TYPE_1"
                   },
                   {
                     "type": "SOME_TYPE_3"
                   }
                 ]
               }>
            """.trimIndent()
         )
      }
   }
)
