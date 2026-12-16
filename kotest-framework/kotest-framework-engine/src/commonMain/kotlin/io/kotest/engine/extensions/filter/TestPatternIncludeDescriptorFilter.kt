package io.kotest.engine.extensions.filter

import io.kotest.core.Logger
import io.kotest.core.descriptors.Descriptor
import io.kotest.core.descriptors.DescriptorId
import io.kotest.engine.extensions.TestPattern
import io.kotest.engine.extensions.TestPatternParser

abstract class TestPatternIncludeDescriptorFilter : DescriptorFilter {

   private val logger = Logger(TestPatternIncludeDescriptorFilter::class)

   fun filter(pattern: String, descriptor: Descriptor): DescriptorFilterResult {
      logger.log { Pair(descriptor.toString(), "Testing against include pattern $pattern") }
      val testPattern = TestPatternParser.parse(pattern)
      return if (match(testPattern, descriptor))
         DescriptorFilterResult.Include
      else
         DescriptorFilterResult.Exclude(null)
   }

   /**
    * Returns true if [pattern] names [spec] by its fully qualified class name (optionally followed by a
    * test path). Package-only and wildcard patterns never select a spec explicitly.
    */
   protected fun isExplicitlySelected(pattern: String, spec: Descriptor.SpecDescriptor): Boolean {
      if (pattern.isBlank()) return false
      val testPattern = TestPatternParser.parse(pattern)
      val className = testPattern.className ?: return false
      if (testPattern.subpackages || className.contains('*')) return false
      val fqn = if (testPattern.packageName.isEmpty()) className else testPattern.packageName + "." + className
      return fqn == spec.id.value
   }

   private fun match(pattern: TestPattern, descriptor: Descriptor): Boolean {
      logger.log { Pair(descriptor.toString(), "Testing pattern $pattern against $descriptor") }
      if (pattern.className == null) return packageMatch(pattern, descriptor.spec())
      val spec: Descriptor = Descriptor.SpecDescriptor(DescriptorId(pattern.packageName + "." + pattern.className))
      val tests = pattern.contexts.fold(spec) { acc, op -> acc.append(op) }
      return descriptor.normalizeLineBreaks().hasSharedPath(tests)
   }

   private fun Descriptor.normalizeLineBreaks(): Descriptor = when (this) {
      is Descriptor.SpecDescriptor -> this
      is Descriptor.TestDescriptor -> Descriptor.TestDescriptor(
         parent.normalizeLineBreaks(),
         DescriptorId(id.value.removeLineBreaks())
      )
   }

   private fun String.removeLineBreaks(): String = replace(Regex("\r\n|\n|\r"), " ")

   private fun packageMatch(
      pattern: TestPattern,
      descriptor: Descriptor.SpecDescriptor
   ): Boolean {
      val pck = descriptor.id.value.substringBeforeLast(".") // grabs just the package by dropping the class name
      return if (pattern.subpackages) pck.startsWith(pattern.packageName) else pck == pattern.packageName
   }
}
