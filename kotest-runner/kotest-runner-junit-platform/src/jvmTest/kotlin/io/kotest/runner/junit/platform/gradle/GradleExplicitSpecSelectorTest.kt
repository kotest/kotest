package io.kotest.runner.junit.platform.gradle

import io.kotest.core.descriptors.Descriptor
import io.kotest.core.descriptors.DescriptorId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue

class GradleExplicitSpecSelectorTest : FunSpec({

   val spec = Descriptor.SpecDescriptor(DescriptorId("io.kotest.runner.junit.platform.gradle.SomeSpec"))

   // mirrors how Gradle's TestSelectionMatcher turns --tests args into regexes
   fun gradlePattern(arg: String): String =
      arg.split("*").joinToString(".*") { if (it.isEmpty()) "" else "\\Q$it\\E" }

   fun selected(vararg args: String): Boolean =
      GradleExplicitSpecSelector(args.map { gradlePattern(it) }.toSet()).isExplicitlySelected(spec)

   test("the fully qualified spec name selects the spec explicitly") {
      selected("io.kotest.runner.junit.platform.gradle.SomeSpec").shouldBeTrue()
   }

   test("the fully qualified spec name followed by a test path selects the spec explicitly") {
      selected("io.kotest.runner.junit.platform.gradle.SomeSpec.a context -- a test").shouldBeTrue()
   }

   test("any one of several patterns can select the spec explicitly") {
      selected("io.other.*", "io.kotest.runner.junit.platform.gradle.SomeSpec").shouldBeTrue()
   }

   test("no patterns do not select the spec") {
      selected().shouldBeFalse()
   }

   test("package, wildcard, simple name and other spec patterns do not select the spec") {
      selected("io.kotest.runner.junit.platform.gradle").shouldBeFalse()
      selected("io.kotest.runner.junit.platform.gradle.*").shouldBeFalse()
      selected("io.*.SomeSpec").shouldBeFalse()
      selected("*SomeSpec").shouldBeFalse()
      selected("io.kotest.runner.junit.platform.gradle.Some*").shouldBeFalse()
      selected("io.kotest.runner.junit.platform.gradle.SomeSpec*").shouldBeFalse()
      selected("SomeSpec").shouldBeFalse()
      selected("io.kotest.runner.junit.platform.gradle.SomeSpecOther").shouldBeFalse()
   }
})
