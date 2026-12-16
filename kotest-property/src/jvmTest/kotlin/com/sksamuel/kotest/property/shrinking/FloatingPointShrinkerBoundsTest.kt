package com.sksamuel.kotest.property.shrinking

import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.style.FunSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ranges.shouldBeIn
import io.kotest.property.Arb
import io.kotest.property.RTree
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.double
import io.kotest.property.arbitrary.float
import io.kotest.property.arbitrary.numericDouble
import io.kotest.property.arbitrary.numericFloat

/**
 * [io.kotest.property.arbitrary.DoubleShrinker] and [io.kotest.property.arbitrary.FloatShrinker] drop
 * digits without looking at the generator range, so shrinking 5.341802 from a 5.25..5.75 arb used to
 * end at 5.0, a value the arb can never produce.
 */
@EnabledIf(LinuxOnlyGithubCondition::class)
class FloatingPointShrinkerBoundsTest : FunSpec({

   test("Arb.double shrinks should stay within the generator bounds") {
      shrinkCandidates(Arb.double(5.25, 5.75, includeNaNs = false)).forAll { it shouldBeIn 5.25..5.75 }
   }

   test("Arb.double shrinks of a negative range should stay within the generator bounds") {
      shrinkCandidates(Arb.double(-5.75, -5.25, includeNaNs = false)).forAll { it shouldBeIn -5.75..-5.25 }
   }

   test("Arb.numericDouble shrinks should stay within the generator bounds") {
      shrinkCandidates(Arb.numericDouble(12363.0, 772183.0)).forAll { it shouldBeIn 12363.0..772183.0 }
   }

   test("Arb.float shrinks should stay within the generator bounds") {
      shrinkCandidates(Arb.float(5.25f, 5.75f, includeNaNs = false)).forAll { it shouldBeIn 5.25f..5.75f }
   }

   test("Arb.float shrinks of a negative range should stay within the generator bounds") {
      shrinkCandidates(Arb.float(-5.75f, -5.25f, includeNaNs = false)).forAll { it shouldBeIn -5.75f..-5.25f }
   }

   test("Arb.numericFloat shrinks should stay within the generator bounds") {
      shrinkCandidates(Arb.numericFloat(12363f, 772183f)).forAll { it shouldBeIn 12363f..772183f }
   }
})

/**
 * Draws [samples] values from [arb] and returns every candidate in the shrink trees of those samples.
 * The floating point shrinkers return at most one candidate per step, so the whole tree is walked.
 */
private fun <A> shrinkCandidates(arb: Arb<A>, samples: Int = 100): List<A> {
   val rs = RandomSource.seeded(1234L)
   val candidates = arb.samples(rs).take(samples).flatMap { collect(it.shrinks) }.toList()
   candidates.shouldNotBeEmpty()
   return candidates
}

private fun <A> collect(tree: RTree<A>): List<A> =
   tree.children.value.flatMap { listOf(it.value()) + collect(it) }
