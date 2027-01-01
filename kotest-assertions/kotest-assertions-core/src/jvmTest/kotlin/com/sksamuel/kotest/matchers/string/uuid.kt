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

      "Should pass for the versions 6, 7 and 8 of RFC 9562" {
         // test vectors from the appendices A and B of the RFC
         mapOf(
            UUIDVersion.V6 to "1EC9414C-232A-6B00-B3C8-9F6BDECED846",
            UUIDVersion.V7 to "017F22E2-79B0-7CC3-98C4-DC0C0C07398F",
            UUIDVersion.V8 to "2489E9AD-2EE2-8E00-8EC9-32D5F69181C0",
         ).forAll { (version, uuid) ->
            uuid.shouldBeUUID()
            uuid.shouldBeUUID(version)
            uuid.shouldNotBeUUID(UUIDVersion.V4)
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
