package io.kotest.engine.spec

import io.kotest.core.NamedTag
import io.kotest.core.annotation.Ignored
import io.kotest.core.annotation.Tags
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.tags.tags
import io.kotest.engine.test.TestResult
import io.kotest.matchers.shouldBe

/**
 * On the JVM, annotations captured for a spec (eg passed to a hand-built [SpecRef.Function]) must not hide
 * the annotations that reflection finds on it.
 */
class CapturedAnnotationsReflectionTest : FunSpec({

   test("annotations found via reflection are still used when other annotations were captured") {
      val ref = SpecRef.Function(
         { ReflectedIgnoredSpec() },
         ReflectedIgnoredSpec::class,
         "ReflectedIgnoredSpec",
         listOf(Tags("Captured")),
      )
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(ref)
         .execute()
      collector.specs[ReflectedIgnoredSpec::class] shouldBe TestResult.Ignored("""Disabled by @Ignored(reason="reflected")""")
   }

   test("tags captured after the first tag lookup are still used") {
      LateTaggedSpec::class.tags(false) shouldBe setOf(NamedTag("Reflected"))
      SpecRef.Function({ LateTaggedSpec() }, LateTaggedSpec::class, "LateTaggedSpec", listOf(Tags("Captured")))
      LateTaggedSpec::class.tags(false) shouldBe setOf(NamedTag("Reflected"), NamedTag("Captured"))
   }

   test("tags combine captured and reflected annotations") {
      SpecRef.Function({ ReflectedTagsSpec() }, ReflectedTagsSpec::class, "ReflectedTagsSpec", listOf(Tags("Captured")))
      ReflectedTagsSpec::class.specAnnotations(setOf())
         .filterIsInstance<Tags>()
         .flatMap { it.values.toList() }
         .toSet() shouldBe setOf("Captured", "Reflected")
   }
})

@Ignored("reflected")
private class ReflectedIgnoredSpec : FunSpec({
   test("ignored") { error("boom") }
})

@Tags("Reflected")
private class ReflectedTagsSpec : FunSpec()

@Tags("Reflected")
private class LateTaggedSpec : FunSpec()
