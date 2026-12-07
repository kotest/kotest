package com.sksamuel.kotest.property.seed

import io.kotest.common.ExperimentalKotest
import io.kotest.core.descriptors.DescriptorPath
import io.kotest.core.descriptors.DescriptorPathContextElement
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.property.Arb
import io.kotest.property.EdgeConfig
import io.kotest.property.PropTestConfig
import io.kotest.property.PropertyTesting
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import io.kotest.property.default
import io.kotest.property.seed.deriveSeed
import kotlinx.coroutines.currentCoroutineContext

@OptIn(ExperimentalKotest::class)
class DerivedSeedTest : FunSpec({

   afterTest {
      PropertyTesting.defaultSeed = null
      PropertyTesting.writeFailedSeed = true
   }

   test("a derived seed should be the same on every platform") {
      // computed independently of this code, by FNV-1a 64 over the UTF-16 code units of "<path>#<index>"
      val path = DescriptorPath("com.example.MySpec/outer -- inner é")
      deriveSeed(123L, path, 0) shouldBe 7244029740337801682L
      deriveSeed(123L, path, 1) shouldBe 7244028640826173325L
   }

   test("each property test in a test should generate its values from the seed derived for its position") {
      PropertyTesting.defaultSeed = 123L
      PropertyTesting.writeFailedSeed = false
      val path = currentCoroutineContext()[DescriptorPathContextElement].shouldNotBeNull().path
      val arb = Arb.int(0..1_000_000)

      val first = mutableListOf<Int>()
      checkAll(PropTestConfig(iterations = 20), arb) { first.add(it) }
      val second = mutableListOf<Int>()
      checkAll(PropTestConfig(iterations = 20), arb) { second.add(it) }

      fun expected(index: Int) = arb.generate(RandomSource.seeded(deriveSeed(123L, path, index)), EdgeConfig.default())
         .take(20).map { it.value }.toList()
      first shouldBe expected(0)
      second shouldBe expected(1)
      first shouldNotBe second
   }
})
