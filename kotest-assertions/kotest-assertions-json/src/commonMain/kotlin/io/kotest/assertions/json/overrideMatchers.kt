package io.kotest.assertions.json

import io.kotest.assertions.json.comparisons.compare
import io.kotest.matchers.MatcherResult

/**
 * Custom comparison for a JSON subtree, registered in [CompareJsonOptions.overrideMatchers].
 *
 * The matcher receives both the expected and the actual subtree, plus the active
 * [CompareJsonOptions], and decides whether they match; when it matches, structural
 * comparison of the subtree is skipped entirely.
 */
fun interface JsonSubtreeMatcher {

   /**
    * Compares the [expected] and [actual] subtrees. The [options] are the ones configured
    * on the enclosing comparison, so a matcher can compare nested values consistently
    * with the surrounding assertion (or deliberately deviate from them).
    *
    * @return a [MatcherResult]; [MatcherResult.passed] decides the outcome and
    * [MatcherResult.failureMessage] is rendered, prefixed with the subtree path,
    * when the overall assertion fails.
    */
   fun assert(expected: JsonNode, actual: JsonNode, options: CompareJsonOptions): MatcherResult
}

/**
 * Renders a comparison path — a list of object keys and bracketed array indexes — in the
 * dotted form used as the key of [CompareJsonOptions.overrideMatchers], matching the format
 * of the paths in comparison error messages.
 *
 * E.g. `listOf("users", "[0]", "name")` becomes `users.[0].name`; the empty path becomes "".
 */
internal fun List<String>.toJsonPath(): String = joinToString(".")

/**
 * Returns a [JsonSubtreeMatcher] that passes when every element of the expected array
 * is matched by some element of the actual array, ignoring order and allowing the actual
 * array to contain extra elements.
 *
 * Elements are compared as JSON subtrees with the options of the enclosing comparison,
 * so e.g. an outer `fieldComparison = FieldComparison.Lenient` also applies to the elements.
 * The [CompareJsonOptions.overrideMatchers] of the enclosing options are not applied inside
 * the elements — they are compared structurally, since elements match in any order and so a
 * nested path has no stable meaning.
 *
 * This is the "partial array match" — the actual array must cover the expected one,
 * but may contain more:
 *
 * ```kotlin
 * """{ "users": [{ "name": "sam" }, { "name": "bob" }] }""" shouldEqualJson {
 *    fieldComparison = FieldComparison.Lenient
 *    overrideMatchers = mapOf("users" to matchArraysContainingAll())
 *    """{ "users": [{ "name": "sam", "age": 3 }] }"""
 * }
 * ```
 */
fun matchArraysContainingAll(): JsonSubtreeMatcher = JsonSubtreeMatcher { expected, actual, options ->
   if (expected !is JsonNode.ArrayNode || actual !is JsonNode.ArrayNode) {
      MatcherResult(
         false,
         { "expected both subtrees to be arrays but expected was ${expected.type()} and actual was ${actual.type()}" },
         { "Expected values to not match" }
      )
   } else {
      // Elements are compared with the path reset to the root, so keeping the override rules
      // here would re-apply them to every element as if it were the whole document — e.g. the
      // "" rule would demand each object element be an array. Elements match in any order, so
      // nested override keys have no stable meaning; they are dropped for element comparison.
      val elementOptions = CompareJsonOptions(
         options.propertyOrder,
         options.arrayOrder,
         options.fieldComparison,
         options.numberFormat,
         options.typeCoercion,
      )
      val missing = missingElements(expected.elements, actual.elements, elementOptions)

      if (missing.isEmpty()) {
         MatcherResult(
            true,
            { "Expected values to not match" },
            { "all elements of ${show(expected)} were found in ${show(actual)}" }
         )
      } else {
         MatcherResult(
            false,
            { "expected element(s) ${missing.joinToString(", ") { show(it) }} not found in ${show(actual)}" },
            { "Expected values to not match" }
         )
      }
   }
}

private fun missingElements(
   expected: List<JsonNode>,
   actual: List<JsonNode>,
   options: CompareJsonOptions,
): List<JsonNode> {
   val remaining = actual.indices.toMutableList()
   val paired = mutableMapOf<Int, Int>()
   val revisited = mutableSetOf<Int>()
   val matches = mutableMapOf<Int, BooleanArray>()

   fun pair(index: Int): Boolean {
      if (remaining.isEmpty()) return false
      val queue = ArrayDeque<Int>()
      val previous = mutableMapOf<Int, Int>()
      queue.add(index)
      while (queue.isNotEmpty()) {
         var current = queue.removeFirst()

         // Cache comparisons only when we repeatedly search for a replacement for the same element.
         fun accepts(candidate: Int) = compare(emptyList(), expected[current], actual[candidate], options).isEmpty()
         val cached = if (current != index && !revisited.add(current)) {
            matches.getOrPut(current) { BooleanArray(actual.size, ::accepts) }
         } else null

         fun matchesCandidate(candidate: Int) = cached?.get(candidate) ?: accepts(candidate)
         val free = remaining.indexOfFirst(::matchesCandidate)
         if (free != -1) {
            // Move the free element back along the path until the new expectation has a match.
            var value = remaining.removeAt(free)
            while (true) {
               value = paired.put(current, value) ?: return true
               current = previous.getValue(current)
            }
         }

         // An earlier expectation may have taken the only match for this one.
         // See if it can use another element instead.
         if (previous.size == paired.size) continue
         for ((other, value) in paired) {
            if (other !in previous && matchesCandidate(value)) {
               previous[other] = current
               queue.add(other)
            }
         }
      }

      // None of the visited pairs can reach a free element. They must stay matched
      // among themselves, so later expectations need not search them again.
      paired.keys.removeAll(previous.keys)
      return false
   }

   return expected.filterIndexed { index, _ -> !pair(index) }
}

/**
 * Returns a [JsonSubtreeMatcher] that compares string subtrees ignoring case.
 *
 * ```kotlin
 * """{ "name": "sam" }""" shouldEqualJson {
 *    overrideMatchers = mapOf("name" to matchStringsIgnoringCase())
 *    """{ "name": "SAM" }"""
 * }
 * ```
 */
fun matchStringsIgnoringCase(): JsonSubtreeMatcher = JsonSubtreeMatcher { expected, actual, _ ->
   if (expected !is JsonNode.StringNode || actual !is JsonNode.StringNode) {
      MatcherResult(
         false,
         { "expected both subtrees to be strings but expected was ${expected.type()} and actual was ${actual.type()}" },
         { "Expected values to not match" }
      )
   } else {
      MatcherResult(
         expected.value.equals(actual.value, ignoreCase = true),
         { "expected '${expected.value}' but was '${actual.value}' (ignoring case)" },
         { "Expected values to not match" }
      )
   }
}
