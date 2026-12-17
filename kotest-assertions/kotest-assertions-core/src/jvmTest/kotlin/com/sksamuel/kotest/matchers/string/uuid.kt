package com.sksamuel.kotest.matchers.string

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.string.UUIDVersion
import io.kotest.matchers.string.shouldBeUUID
import io.kotest.matchers.string.shouldNotBeUUID
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.arbitrary.uuid
import io.kotest.property.checkAll

class ShouldBeUUIDTest : FreeSpec({

   "Should be UUID" - {
      "Should pass for Java generated UUIDs" {
         Arb.uuid().checkAll(100) { uuid ->
            uuid.toString().shouldBeUUID()
            uuid.toString().uppercase().shouldBeUUID()
            uuid.toString().lowercase().shouldBeUUID()
            shouldThrow<AssertionError> { uuid.toString().shouldNotBeUUID() }
         }
      }

      "Should pass for nil UUID" {
         "00000000-0000-0000-0000-000000000000".shouldBeUUID()
         shouldThrow<AssertionError> { "00000000-0000-0000-0000-000000000000".shouldNotBeUUID() }
      }

      "Should fail for nil UUID if it should be considered invalid" {
         shouldThrow<AssertionError> { "00000000-0000-0000-0000-000000000000".shouldBeUUID(considerNilValid = false) }
         "00000000-0000-0000-0000-000000000000".shouldNotBeUUID(considerNilValid = false)
      }

      "Should fail for UUIDs whose variant is not the one of RFC 4122" {
         listOf("0", "7", "c", "f").forAll { variant ->
            val uuid = "123e4567-e89b-12d3-${variant}456-426655440000"
            shouldThrow<AssertionError> { uuid.shouldBeUUID() }
            shouldThrow<AssertionError> { uuid.shouldBeUUID(UUIDVersion.V1) }
            uuid.shouldNotBeUUID()
         }
         listOf("8", "9", "a", "b").forAll { variant ->
            "123e4567-e89b-12d3-${variant}456-426655440000".shouldBeUUID(UUIDVersion.V1)
         }
      }

      "Should fail for strings" {
         Arb.string(31, 41).checkAll(iterations = 100) { str ->
            shouldThrow<AssertionError> { str.shouldBeUUID() }
            str.shouldNotBeUUID()
         }
      }

      "Should fail for UUIDs without hyphens (not in accordance with specification)" {
         Arb.uuid().checkAll { uuid ->
            val nonHyphens = uuid.toString().replace("-", "")
            nonHyphens.shouldNotBeUUID()
            shouldThrow<AssertionError> { nonHyphens.shouldBeUUID() }
         }
      }
   }
})
