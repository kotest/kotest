package io.kotest.assertions.json

import io.kotest.assertions.shouldFail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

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

      test("a missing expected field does not also report a field order difference") {
         shouldFail {
            """{ "a": 1, "c": 3 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2, "c": 3 }"""
         }.message.apply {
            shouldContain("The top level object was missing expected field(s) [b]")
            shouldNotContain("expected field 1 to be")
         }
      }

      test("an extra field between expected fields passes") {
         """{ "a": 1, "x": 0, "b": 2 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
      }

      test("extra fields before and after expected fields pass") {
         """{ "x": 0, "a": 1, "b": 2, "y": 0 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
      }

      test("expected fields out of order still fail when extra fields are present") {
         shouldFail {
            """{ "b": 2, "x": 0, "a": 1 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
         }.message.apply {
            shouldContain("The top level object expected field 0 to be 'a' but was 'b'")
            shouldContain("The top level object expected field 1 to be 'b' but was 'a'")
         }
      }

      test("values are still compared when extra fields are present") {
         shouldFail {
            """{ "a": 1, "x": 0, "b": 3 }""" shouldEqualJsonInOrderIgnoringExtraFields """{ "a": 1, "b": 2 }"""
         }.message shouldContain "At 'b' expected 2 but was 3"
      }
   }
)
