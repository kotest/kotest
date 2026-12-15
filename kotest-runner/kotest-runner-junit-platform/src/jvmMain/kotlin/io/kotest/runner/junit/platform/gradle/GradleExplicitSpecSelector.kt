package io.kotest.runner.junit.platform.gradle

import io.kotest.core.descriptors.Descriptor
import io.kotest.engine.extensions.filter.ExplicitSpecSelector

/**
 * An [ExplicitSpecSelector] backed by the include patterns of Gradle's `ClassMethodNameFilter`
 * (from `--tests` or `filter { includeTestsMatching(..) }`).
 *
 * Gradle turns each pattern into a regex by quoting the literal parts and replacing each `*` with `.*`,
 * eg `io.kotest.SomeTest` becomes `\Qio.kotest.SomeTest\E`. A spec is explicitly selected when a pattern
 * has no wildcard and is the spec's fully qualified name, optionally followed by a test path.
 */
internal class GradleExplicitSpecSelector(private val patterns: Set<String>) : ExplicitSpecSelector {

   override fun isExplicitlySelected(spec: Descriptor.SpecDescriptor): Boolean {
      val fqn = spec.id.value
      return patterns.any { pattern ->
         val literal = literal(pattern) ?: return@any false
         literal == fqn || literal.startsWith("$fqn.")
      }
   }

   /**
    * Returns the literal string of a quoted Gradle pattern, or null if the pattern contains a wildcard.
    */
   private fun literal(pattern: String): String? {
      if (!pattern.startsWith(QUOTE_START) || !pattern.endsWith(QUOTE_END)) return null
      val inner = pattern.removePrefix(QUOTE_START).removeSuffix(QUOTE_END)
      return if (inner.contains(QUOTE_END)) null else inner
   }

   private companion object {
      const val QUOTE_START = "\\Q"
      const val QUOTE_END = "\\E"
   }
}
