package com.sksamuel.kotest.engine.spec.execution.enabled

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.Isolate
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.descriptors.toDescriptor
import io.kotest.core.extensions.Extension
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.config.KotestEngineProperties
import io.kotest.engine.config.ProjectConfigResolver
import io.kotest.engine.extensions.filter.IncludeDescriptorFilter
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.spec.execution.enabled.DoNotDiscoverAnnotationSpecRefEnabledExtension
import io.kotest.engine.spec.execution.enabled.EnabledOrDisabled
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

@EnabledIf(LinuxOnlyGithubCondition::class)
@Isolate
class DoNotDiscoverAnnotationSpecRefEnabledExtensionTest : FunSpec({

   fun isEnabled(ref: SpecRef, vararg extensions: Extension): EnabledOrDisabled {
      val config = object : AbstractProjectConfig() {
         override val extensions: List<Extension> = extensions.toList()
      }
      return DoNotDiscoverAnnotationSpecRefEnabledExtension(ProjectConfigResolver(config)).isEnabled(ref)
   }

   val disabled = EnabledOrDisabled.Disabled(DoNotDiscoverAnnotationSpecRefEnabledExtension.REASON)
   val heavy = HeavySpec::class.toDescriptor()

   test("a spec without @DoNotDiscover is enabled") {
      isEnabled(SpecRef.Reference(PlainSpec::class)) shouldBe EnabledOrDisabled.Enabled
   }

   test("a @DoNotDiscover spec is disabled when nothing selects it") {
      isEnabled(SpecRef.Reference(HeavySpec::class)) shouldBe disabled
   }

   test("a @DoNotDiscover spec is enabled when selected explicitly") {
      isEnabled(SpecRef.Reference(HeavySpec::class), IncludeDescriptorFilter(heavy)) shouldBe EnabledOrDisabled.Enabled
   }

   test("a @DoNotDiscover spec is enabled when a test inside it is selected explicitly") {
      isEnabled(
         SpecRef.Reference(HeavySpec::class),
         IncludeDescriptorFilter(heavy.append("a"))
      ) shouldBe EnabledOrDisabled.Enabled
   }

   test("a @DoNotDiscover spec is disabled when a different spec is selected explicitly") {
      isEnabled(
         SpecRef.Reference(HeavySpec::class),
         IncludeDescriptorFilter(PlainSpec::class.toDescriptor())
      ) shouldBe disabled
   }

   test("a @DoNotDiscover spec is enabled when KOTEST_TEST_ENABLED_OVERRIDE is set") {
      try {
         System.setProperty(KotestEngineProperties.KOTEST_TEST_ENABLED_OVERRIDE, "true")
         isEnabled(SpecRef.Reference(HeavySpec::class)) shouldBe EnabledOrDisabled.Enabled
      } finally {
         System.getProperties().remove(KotestEngineProperties.KOTEST_TEST_ENABLED_OVERRIDE)
      }
   }

   test("the engine skips a @DoNotDiscover spec without instantiating it") {
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(SpecRef.Reference(BoomSpec::class), SpecRef.Reference(PlainSpec::class))
         .execute()
      collector.specs[BoomSpec::class]!!.isIgnored.shouldBeTrue()
      collector.specs[PlainSpec::class]!!.isSuccess.shouldBeTrue()
      collector.tests.keys.map { it.specClass }.toSet() shouldBe setOf(PlainSpec::class)
   }

   test("the engine runs a @DoNotDiscover spec that is selected explicitly") {
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(SpecRef.Reference(HeavySpec::class))
         .addExtension(IncludeDescriptorFilter(heavy))
         .execute()
      collector.specs[HeavySpec::class]!!.isIgnored.shouldBeFalse()
      collector.result("a")!!.isSuccess.shouldBeTrue()
   }
})

private class PlainSpec : FunSpec({
   test("b") {}
})

@DoNotDiscover
private class HeavySpec : FunSpec({
   test("a") {}
})

@DoNotDiscover
private class BoomSpec : FunSpec({
   error("boom")
})
