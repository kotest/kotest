@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package com.sksamuel.kotest.property.arbitrary

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.string.shouldMatch
import io.kotest.property.Arb
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.UUIDVersion
import io.kotest.property.arbitrary.take
import io.kotest.property.arbitrary.uuid

class UuidCommonTest : FunSpec({
   UUIDVersion.entries.forEach { version ->
      test("Arb.uuid generates parseable $version UUIDs on every target") {
         Arb.uuid(uuidVersion = version, allowNilValue = false).take(20).forEach {
            it.toString().shouldMatch(version.uuidRegex)
         }
      }

      test("Arb.uuid generates $version UUIDs with the RFC 9562 variant") {
         // the variant bits of a versioned UUID are 10xx, so the first digit of the fourth group is 8, 9, a or b
         Arb.uuid(uuidVersion = version, allowNilValue = false).take(200, RandomSource.seeded(1234L)).forEach {
            it.toString()[19] shouldBeIn listOf('8', '9', 'a', 'b')
         }
      }
   }
})
