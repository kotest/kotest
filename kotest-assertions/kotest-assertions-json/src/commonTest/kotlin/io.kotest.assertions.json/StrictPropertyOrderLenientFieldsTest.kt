package io.kotest.assertions.json

import io.kotest.assertions.shouldFail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain

class StrictPropertyOrderLenientFieldsTest : FunSpec(
   {
      infix fun String.shouldEqualJsonInOrderIgnoringExtraFields(expected: String) = this shouldEqualJson {
         propertyOrder = PropertyOrder.Strict
         fieldComparison = FieldComparison.Lenient
         expected
      }

      test("a missing expected field fails") {
         shouldFail {
            """{ "a": 1 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
         }.message shouldContain "The top level object was missing expected field(s) [b]"
      }

      test("a missing expected field in a nested object fails") {
         shouldFail {
            """{ "a": { "b": 1 } }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": { "b": 1, "c": 2 } }"""
         }.message shouldContain "At 'a' object was missing expected field(s) [c]"
      }

      test("a missing expected field between other fields fails") {
         shouldFail {
            """{ "a": 1, "c": 3 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2, "c": 3 }"""
         }.message shouldContain "The top level object was missing expected field(s) [b]"
      }

      test("an extra field after the expected fields passes") {
         """{ "a": 1, "b": 2, "x": 0 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
      }
   }
)
