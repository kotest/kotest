@file:Suppress("RETURN_VALUE_NOT_USED_COERCION")

package io.kotest.permutations.seeds

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.common.ExperimentalKotest
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.paths.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.permutations.PermutationTesting
import io.kotest.permutations.permutations
import io.kotest.property.PropertyTesting
import io.kotest.property.seed.seedDirectory
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.readText

@OptIn(ExperimentalKotest::class)
class PersistSeedsTest : FunSpec({

   fun clearSeedDirectory() {
      @OptIn(ExperimentalPathApi::class)
      seedDirectory().deleteRecursively()
   }

   beforeTest {
      PropertyTesting.writeFailedSeed = true
   }

   afterTest {
      PermutationTesting.defaultSeed = null
   }

   test("failed tests should persist seeds") {
      PermutationTesting.defaultSeed = 2344324
      shouldThrowAny {
         permutations {
            check {
               1 shouldBe 0
            }
         }
      }
      seedDirectory()
         .resolve("io.kotest.permutations.seeds.PersistSeedsTest_failed tests should persist seeds")
         .readText().shouldBe("2344324")
   }

   test("failed tests should persist seeds even for illegal chars in the test name ():<>/\\") {
      PermutationTesting.defaultSeed = 623515
      shouldThrowAny {
         permutations {
            check {
               1 shouldBe 0
            }
         }
      }
      seedDirectory()
         .resolve("io.kotest.permutations.seeds.PersistSeedsTest_failed tests should persist seeds even for illegal chars in the test name _______")
         .readText().shouldBe("623515")
   }

   test("when write seeds is disabled, failed tests should not persist seeds") {
      clearSeedDirectory()
      shouldThrowAny {
         permutations {
            writeFailedSeed = false
            check { error("boom") }
         }
      }
      seedDirectory().shouldNotExist()
   }

   test("a successful test should not write seed") {
      clearSeedDirectory()
      permutations {
         check { }
      }
      seedDirectory().shouldNotExist()
   }
})
