package io.kotest.matchers.string

import io.kotest.assertions.print.print
import io.kotest.assertions.submatching.describePartialMatchesInStringForSuffix
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.neverNullMatcher
import io.kotest.matchers.should
import io.kotest.matchers.shouldNot

infix fun <A : CharSequence> A?.shouldEndWith(suffix: CharSequence): A {
   this should endWith(suffix)
   return this!!
}

infix fun <A : CharSequence> A?.shouldNotEndWith(suffix: CharSequence): A {
   this shouldNot endWith(suffix)
   return this!!
}

fun endWith(suffix: CharSequence): Matcher<CharSequence?> = neverNullMatcher { value ->

   val escapedValue = StringPreprocessor.process(value)
   val escapedSuffix = StringPreprocessor.process(suffix)

   val passed = escapedValue.endsWith(escapedSuffix)
   val shortMessage = "${escapedValue.print().value} should end with ${escapedSuffix.print().value}"
   val possibleSubmatches = if (passed) "" else describePartialMatchesInStringForSuffix(escapedSuffix, escapedValue).toString()
   val message = listOf(shortMessage, possibleSubmatches).filter { it.isNotEmpty() }.joinToString("\n")
   MatcherResult(
      passed,
      { message },
      { "${escapedValue.print().value} should not end with ${escapedSuffix.print().value}" }
   )
}

infix fun <A : CharSequence?> A.shouldEndWith(regex: Regex): A {
   this should endWith(regex)
   return this
}

fun endWith(regex: Regex): Matcher<CharSequence?> {
   val anchoredRegex = regex.anchoredAtEnd()
   return neverNullMatcher { value ->
      val escapedValue = StringPreprocessor.process(value)
      MatcherResult(
         anchoredRegex.matchesAt(escapedValue, 0),
         { "${value.print().value} should end with regex ${regex.pattern}" },
         { "${value.print().value} should not end with regex ${regex.pattern}" }
      )
   }
}

/**
 * Builds a regex that matches when this regex has a match that ends where the input ends.
 * `[\s\S]*` crosses line breaks and tries the last positions first, as `.*` did before.
 * `(?![\s\S])` is used because `$` also matches before a final line break on the JVM, and JS has no `\z`.
 * On the JVM and native, [Regex.options] also holds the flags the pattern turns on by itself (`a(?i)b`),
 * which must not apply to the whole pattern, and LITERAL (from [Regex.fromLiteral]) would make the anchor
 * literal too, so the pattern is escaped instead. The line break ends a trailing comment in COMMENTS mode.
 */
private fun Regex.anchoredAtEnd(): Regex {
   val literal = options.filter { it.name == "LITERAL" }.toSet()
   val body = if (literal.isEmpty()) pattern else Regex.escape(pattern)
   // a pattern written for COMMENTS mode may not compile without it
   val setByBody = runCatching { Regex(body).options }.getOrDefault(emptySet())
   val lineBreak = if (options.any { it.name == "COMMENTS" }) "\n" else ""
   return Regex("[\\s\\S]*(?:$body$lineBreak)(?![\\s\\S])", options - literal - setByBody)
}
