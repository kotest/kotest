package io.kotest.engine.spec

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.descriptors.Descriptor
import io.kotest.core.descriptors.DescriptorId
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.extensions.filter.IncludeDescriptorFilter
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

/**
 * Covers the non-reflective path used on JS, Wasm and Native, where the Kotest symbol processor passes
 * a spec's [DoNotDiscover] annotation to [SpecRef.Function] (see [CapturedAnnotations]). The specs below are not
 * annotated, so this runs the same way on every platform, including the JVM.
 */
class DoNotDiscoverCapturedAnnotationTest : FunSpec({

   val fqn = "io.kotest.engine.spec.CapturedDoNotDiscoverSpec"

   fun ref(): SpecRef = SpecRef.Function(
      { CapturedDoNotDiscoverSpec() },
      CapturedDoNotDiscoverSpec::class,
      fqn,
      listOf(DoNotDiscover()),
   )

   test("a spec ref carrying a captured @DoNotDiscover is skipped when not selected explicitly") {
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(
            ref(),
            SpecRef.Function({ CapturedPlainSpec() }, CapturedPlainSpec::class, "io.kotest.engine.spec.CapturedPlainSpec"),
         )
         .execute()
      collector.specs[CapturedDoNotDiscoverSpec::class]!!.isIgnored.shouldBeTrue()
      collector.tests.keys.map { it.specClass }.toSet() shouldBe setOf(CapturedPlainSpec::class)
   }

   test("a spec ref carrying a captured @DoNotDiscover runs when selected explicitly") {
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(ref())
         .addExtension(IncludeDescriptorFilter(Descriptor.SpecDescriptor(DescriptorId(fqn))))
         .execute()
      collector.specs[CapturedDoNotDiscoverSpec::class]!!.isIgnored.shouldBeFalse()
      collector.result("captured")!!.isSuccess.shouldBeTrue()
   }
})

private class CapturedDoNotDiscoverSpec : FunSpec({
   test("captured") {}
})

private class CapturedPlainSpec : FunSpec({
   test("plain") {}
})
