package com.sksamuel.kotest.engine

import io.kotest.common.fnv1a64
import io.kotest.common.reflection.bestName
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecRef.Reference
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.StringSpec
import io.kotest.core.test.TestCaseOrder
import io.kotest.core.test.config.DefaultTestConfig
import io.kotest.engine.config.SpecConfigResolver
import io.kotest.engine.extensions.EmptyExtensionRegistry
import io.kotest.engine.spec.Materializer
import io.kotest.engine.spec.RandomTestCaseOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class TestCaseOrderTest : FunSpec() {
   init {
      test("sequential test case ordering specified in the spec") {
         run {
           val spec = SequentialSpec()
           Materializer().materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         } shouldBe
            listOf("c", "b", "d", "e", "a")
      }
      test("Lexicographic test case ordering specified in the spec") {
         run {
           val spec = LexicographicSpec()
           Materializer().materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         } shouldBe
            listOf("a", "b", "c", "d", "e")
      }
      test("random test case ordering specified in the spec") {
        val spec = RandomSpecByMethodOverride()
        val a = Materializer().materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
        val spec1 = RandomSpecByMethodOverride()
        val b = Materializer().materialize(spec1, Reference(spec1::class, spec1::class.bestName())).map { it.name.name }
         a shouldNotBe b
      }
      test("random test case ordering specified in default test case") {
        val spec = RandomSpecByDefaultConfig()
        val a = Materializer().materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
        val spec1 = RandomSpecByDefaultConfig()
        val b = Materializer().materialize(spec1, Reference(spec1::class, spec1::class.bestName())).map { it.name.name }
         a shouldNotBe b
      }
      test("sequential test case ordering specified in project config") {
         val p = object : AbstractProjectConfig() {
            override val testCaseOrder = TestCaseOrder.Sequential
         }
         val c = SpecConfigResolver(p, EmptyExtensionRegistry)
         run {
           val spec = UnspecifiedSpec()
           Materializer(c).materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         } shouldBe
            listOf("d", "b", "c", "e", "h", "f", "g", "i", "a", "l", "j", "k", "m", "p", "n", "o", "q", "r")
      }
      test("Lexicographic test case ordering specified in project config") {
         val p = object : AbstractProjectConfig() {
            override val testCaseOrder = TestCaseOrder.Lexicographic
         }
         val c = SpecConfigResolver(p, EmptyExtensionRegistry)
         run {
           val spec = UnspecifiedSpec()
           Materializer(c).materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         } shouldBe
            listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r")
      }
      test("random test case ordering specified in project config") {
         val p = object : AbstractProjectConfig() {
            override val testCaseOrder = TestCaseOrder.Random
         }
         // each resolver stands in for a separate engine run, and each run picks its own seed
         val spec = UnspecifiedSpec()
         val a = Materializer(SpecConfigResolver(p, EmptyExtensionRegistry))
            .materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         val spec1 = UnspecifiedSpec()
         val b = Materializer(SpecConfigResolver(p, EmptyExtensionRegistry))
            .materialize(spec1, Reference(spec1::class, spec1::class.bestName())).map { it.name.name }
         a shouldNotBe b
      }
      test("random test case ordering should be stable within an engine run") {
         val p = object : AbstractProjectConfig() {
            override val testCaseOrder = TestCaseOrder.Random
         }
         val c = SpecConfigResolver(p, EmptyExtensionRegistry)
         val spec = UnspecifiedSpec()
         val a = Materializer(c).materialize(spec, Reference(spec::class, spec::class.bestName())).map { it.name.name }
         val spec1 = UnspecifiedSpec()
         val b = Materializer(c).materialize(spec1, Reference(spec1::class, spec1::class.bestName())).map { it.name.name }
         a shouldBe b
      }
      test("random test case ordering should be the same on every platform for a given seed") {
         val p = object : AbstractProjectConfig() {
            override val testCaseOrder = TestCaseOrder.Random
            override val randomOrderSeed = 42L
         }
         val spec = UnspecifiedSpec()
         // a fixed fqn, as KClass names are not available on every platform
         Materializer(SpecConfigResolver(p, EmptyExtensionRegistry))
            .materialize(spec, Reference(spec::class, "com.example.UnspecifiedSpec"))
            .map { it.name.name } shouldBe EXPECTED_SEED_42_ORDER
      }
      test("fnv1a64 should match the reference FNV-1a 64-bit values") {
         fnv1a64("") shouldBe -0x340d631b7bdddcdbL // 0xcbf29ce484222325
         fnv1a64("a") shouldBe -0x509c23b379fe1374L // 0xaf63dc4c8601ec8c
         fnv1a64("foobar") shouldBe -0x7a6bbe8e08c69818L // 0x85944171f73967e8
         // non-ASCII, and shaped like the identity property tests derive their seeds from
         fnv1a64("com.example.MySpec/outer -- inner é#0") shouldBe 7244029740337801641L
      }
      test("the seed should be attached once to an error from a shuffled spec, and only from a shuffled spec") {
         val order = RandomTestCaseOrder()
         order.shuffle(listOf(1, 2, 3), 42L, "com.example.Shuffled")

         val shuffledError = AssertionError("boom")
         order.attachSeedTo(shuffledError, "com.example.Shuffled")
         order.attachSeedTo(shuffledError, "com.example.Shuffled")
         shuffledError.suppressedExceptions.map { it.message?.contains("using seed 42.") } shouldBe listOf(true)

         val otherError = AssertionError("boom")
         order.attachSeedTo(otherError, "com.example.NotShuffled")
         otherError.suppressedExceptions shouldBe emptyList()
      }
   }
}

// computed on the JVM; the test asserts every other platform produces the same order
private val EXPECTED_SEED_42_ORDER =
   listOf("i", "a", "f", "g", "m", "p", "r", "q", "d", "j", "o", "e", "k", "n", "b", "h", "c", "l")

class SequentialSpec : StringSpec() {

   override fun testCaseOrder() = TestCaseOrder.Sequential

   init {
      "c" {}
      "b" {}
      "d" {}
      "e" {}
      "a" {}
   }
}

private class LexicographicSpec : StringSpec() {

   override fun testCaseOrder() = TestCaseOrder.Lexicographic

   init {
      "b" {}
      "d" {}
      "a" {}
      "e" {}
      "c" {}
   }
}

private class RandomSpecByMethodOverride : StringSpec() {

   override fun testCaseOrder() = TestCaseOrder.Random

   init {
      "a" {}
      "b" {}
      "c" {}
      "d" {}
      "e" {}
      "f" {}
      "g" {}
      "h" {}
      "i" {}
      "j" {}
      "k" {}
      "l" {}
      "m" {}
      "n" {}
      "o" {}
      "p" {}
      "q" {}
      "r" {}
      "s" {}
      "t" {}
      "u" {}
      "v" {}
   }
}

private class RandomSpecByDefaultConfig : StringSpec() {

   init {

      defaultTestConfig = DefaultTestConfig(testOrder = TestCaseOrder.Random)

      "a" {}
      "b" {}
      "c" {}
      "d" {}
      "e" {}
      "f" {}
      "g" {}
      "h" {}
      "i" {}
      "j" {}
      "k" {}
      "l" {}
      "m" {}
      "n" {}
      "o" {}
      "p" {}
      "q" {}
      "r" {}
      "s" {}
      "t" {}
      "u" {}
      "v" {}
   }
}

private class UnspecifiedSpec : StringSpec() {

   init {
      "d" {}
      "b" {}
      "c" {}
      "e" {}
      "h" {}
      "f" {}
      "g" {}
      "i" {}
      "a" {}
      "l" {}
      "j" {}
      "k" {}
      "m" {}
      "p" {}
      "n" {}
      "o" {}
      "q" {}
      "r" {}
   }
}
