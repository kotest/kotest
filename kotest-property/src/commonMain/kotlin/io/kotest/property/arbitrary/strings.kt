package io.kotest.property.arbitrary

import io.kotest.property.Arb
import io.kotest.property.Shrinker
import io.kotest.property.arbitrary.strings.StringClassifier
import io.kotest.property.asSample
import io.kotest.property.exhaustive.upperLowerCases
import kotlin.random.nextInt

/**
 * Returns an [Arb] where each random value is a String of length between minSize and maxSize.
 * By default, the arb uses a [printableAscii] codepoint generator, but this can be substituted
 * with any codepoint generator. There are many available, such as [katakana] and so on.
 *
 * The edge case values are a string of min length, using the first
 * edge case codepoint provided by the codepoints arb. If the min length is 0 and maxSize > 0, then
 * the edge cases will include a string of length 1 as well.
 */
fun Arb.Companion.string(
   minSize: Int = 0,
   maxSize: Int = 100,
   codepoints: Arb<Codepoint> = Codepoint.printableAscii()
): Arb<String> {

   return ArbitraryBuilder.create { rs ->
      val size = rs.random.nextInt(minSize..maxSize)
      codepoints.take(size, rs).joinToString("") { it.asString() }
   }.withEdgecaseFn { rs ->
      if (minSize == maxSize) null else {
         val lowCodePoint = codepoints.edgecase(rs)
         val min = lowCodePoint?.let { cp -> List(minSize) { cp.value.asString() }.joinToString("") }
         val minPlus1 = lowCodePoint?.let { cp -> List(minSize + 1) { cp.value.asString() }.joinToString("") }
         val edgeCases = listOfNotNull(min, minPlus1)
            .filter { it.length in minSize..maxSize }
         if (edgeCases.isEmpty()) null else edgeCases.random(rs.random).asSample()
      }
   }.withShrinker(StringShrinkerWithMin(minSize))
      .withClassifier(StringClassifier(minSize, maxSize))
      .build()
}

/**
 * Returns an [Arb] where each random value is a String which has a length in the given range.
 * By default the arb uses a [printableAscii] codepoint generator, but this can be substituted
 * with any codepoint generator. There are many available, such as [katakana] and so on.
 *
 * The edge case values are a string of the first value in the range, using the first edge case
 * codepoint provided by the codepoints arb.
 */
fun Arb.Companion.string(range: IntRange, codepoints: Arb<Codepoint> = Codepoint.printableAscii()): Arb<String> =
   Arb.string(range.first, range.last, codepoints)


/**
 * Returns an [Arb] where each random value is a String which has a length in the given range.
 * Each generated [String] contains only acceptable characters.
 *
 * The edge case values are a string of the first value in the range, using the first edge case
 * codepoint provided by the codepoints arb.
 */
fun Arb.Companion.string(range: IntRange, acceptableChars: String) =
   Arb.string(range, acceptableChars.toCodepoints())

internal fun String.toCodepoints(): Arb<Codepoint> = Arb.of(this.map { Codepoint(it.code) })

/**
 * Returns an [Arb] where each random value is a String of length [size].
 * By default the arb uses a [printableAscii] codepoint generator, but this can be substituted
 * with any codepoint generator. There are many available, such as [katakana] and so on.
 *
 * There are no edge case values associated with this arb.
 */
fun Arb.Companion.string(size: Int, codepoints: Arb<Codepoint> = Codepoint.printableAscii()): Arb<String> =
   Arb.string(size, size, codepoints)

/**
 * Shrinks a string. Shrunk variants will be shorter and simplified.
 *
 * Shorter strings will be at least [minLength] codepoints in length, matching how [Arb.Companion.string]
 * counts the size of the strings it generates.
 *
 * Simplified strings will have characters replaced by a character (selected by [simplestCharSelector])
 * of each pre-shrunk value. By default, this is the first character of the pre-shrunk string.
 *
 * When [simplestCharSelector] returns null, no simpler variants will be created.
 *
 * Supplementary codepoints (surrogate pairs) are treated as a single unit, so shrinking never splits
 * them into lone surrogates.
 */
class StringShrinkerWithMin(
   private val minLength: Int = 0,
   private val simplestCharSelector: (preShrinkValue: String) -> Char? = CharSequence::firstOrNull
) : Shrinker<String> {

   override fun shrink(value: String): List<String> {

      val codepoints = value.splitIntoCodepoints()

      val simplest: String? = simplestCharSelector(value)?.let { char ->
         when {
            // the simplest char is the first half of a surrogate pair, so use the whole codepoint
            char.isHighSurrogate() -> codepoints.firstOrNull { it.length == 2 && it[0] == char }
            char.isLowSurrogate() -> null
            else -> char.toString()
         }
      }

      val isShortest = codepoints.size == minLength
      val isSimplest = codepoints.all { it == simplest }

      return buildList {
         if (!isShortest) {
            addAll(shorterVariants(codepoints))
         }
         if (!isSimplest && simplest != null) {
            addAll(simplerVariants(codepoints, simplest))
         }
      }.mapNotNull {
         // ensure the variants are at least minLength long
         when {
            simplest != null -> it + List((minLength - it.size).coerceAtLeast(0)) { simplest }
            it.size >= minLength -> it
            else -> null // this string is too short, so filter it out
         }
      }.map { it.joinToString("") }.distinct()
   }

   private fun simplerVariants(value: List<String>, simplest: String): List<List<String>> =
      listOfNotNull(
         // replace the first and last codepoints that aren't simplest with simplest
         replace(value, simplest, value.indexOfFirst { it != simplest }),
         replace(value, simplest, value.indexOfLast { it != simplest }),
      )

   private fun shorterVariants(value: List<String>) =
      listOf(
         value.take(value.size / 2 + value.size % 2),
         value.takeLast(value.size / 2),
         value.drop(1),
         value.dropLast(1),
      )

   private fun replace(value: List<String>, simplest: String, index: Int) =
      if (index == -1) null else value.toMutableList().also { it[index] = simplest }

   private fun String.splitIntoCodepoints(): List<String> {
      val codepoints = ArrayList<String>(length)
      var i = 0
      while (i < length) {
         val end = if (this[i].isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) i + 2 else i + 1
         codepoints.add(substring(i, end))
         i = end
      }
      return codepoints
   }
}

fun Arb.Companion.upperLowerCase(s: String): Arb<String> {
   return ArbitraryBuilder.create { rs ->
      val upperLower = s.upperLowerCases(rs).iterator()
      upperLower.next()
   }.withEdgecaseFn { rs ->
      listOf(s.uppercase(), s.lowercase()).random(rs.random).asSample()
   }.build()
}
