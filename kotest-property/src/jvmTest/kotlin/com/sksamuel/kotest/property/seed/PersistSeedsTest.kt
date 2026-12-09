package com.sksamuel.kotest.property.seed

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.config.TestConfig
import io.kotest.matchers.paths.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.property.PropertyTesting
import io.kotest.property.checkAll
import io.kotest.property.seed.seedDirectory
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.readText

@EnabledIf(LinuxOnlyGithubCondition::class)
class PersistSeedsTest : FunSpec({

   fun clearSeedDirectory() {
      @OptIn(ExperimentalPathApi::class)
      seedDirectory().deleteRecursively()
   }

   afterTest {
      PropertyTesting.writeFailedSeed = true
      PropertyTesting.defaultSeed = null
   }

   test("failed tests should persist seeds") {
      PropertyTesting.defaultSeed = 2344324
      shouldThrowAny {
         checkAll<Int, Int> { a, _ ->
            a shouldBe 0
         }
      }
      seedDirectory()
         .resolve("com.sksamuel.kotest.property.seed.PersistSeedsTest_failed tests should persist seeds")
         .readText().shouldBe("2344324")
   }

   test("failed tests should persist seeds even for illegal chars ():<>/\\") {
      PropertyTesting.defaultSeed = 623515
      shouldThrowAny {
         checkAll<Int, Int> { a, _ ->
            a shouldBe 0
         }
      }
      seedDirectory()
         .resolve("com.sksamuel.kotest.property.seed.PersistSeedsTest_failed tests should persist seeds even for illegal chars _______")
         .readText().shouldBe("623515")
   }

   test("when write seeds is disabled, failed tests should not persist seeds").config(TestConfig(retries = 5)) {
      clearSeedDirectory()
      PropertyTesting.writeFailedSeed = false
      shouldThrowAny {
         checkAll<Int, Int> { a, b ->
            a shouldBe b
         }
      }
      seedDirectory().shouldNotExist()
   }

   test("a successful test should not write seed") {
      clearSeedDirectory()
      checkAll<Int, Int> { _, _ -> }
      seedDirectory().shouldNotExist()
   }
})
