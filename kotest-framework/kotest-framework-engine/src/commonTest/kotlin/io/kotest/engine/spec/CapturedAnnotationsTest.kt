package io.kotest.engine.spec

import io.kotest.common.Platform
import io.kotest.common.platform
import io.kotest.core.annotation.Condition
import io.kotest.core.annotation.DisabledIf
import io.kotest.core.annotation.DisplayName
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.Ignored
import io.kotest.core.annotation.Isolate
import io.kotest.core.annotation.Parallel
import io.kotest.core.annotation.RequiresPlatform
import io.kotest.core.annotation.RequiresTag
import io.kotest.core.annotation.Tags
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Order
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecExecutionOrder
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.isIsolate
import io.kotest.engine.concurrency.isParallel
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.tags.TagExpression
import io.kotest.engine.test.TestResult
import io.kotest.engine.test.names.DefaultDisplayNameFormatter
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import kotlin.reflect.KClass

/**
 * Covers the non-reflective path used on JS, Wasm and Native, where the Kotest symbol processor passes
 * a spec's annotations to [SpecRef.Function], see [CapturedAnnotations]. The specs below are not
 * annotated, so this runs the same way on every platform, including the JVM.
 */
class CapturedAnnotationsTest : FunSpec({

   suspend fun run(
      vararg refs: SpecRef,
      config: AbstractProjectConfig? = null,
      tags: TagExpression? = null,
   ): CollectingTestEngineListener {
      val collector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withProjectConfig(config)
         .withTagExpression(tags)
         .withSpecRefs(*refs)
         .execute()
      return collector
   }

   fun CollectingTestEngineListener.ignoredReason(kclass: KClass<*>): String? =
      (specs[kclass] as? TestResult.Ignored)?.reason

   test("@Ignored") {
      val ref = SpecRef.Function({ IgnoredSpec() }, IgnoredSpec::class, "IgnoredSpec", listOf(Ignored("flaky")))
      run(ref).ignoredReason(IgnoredSpec::class) shouldBe """Disabled by @Ignored(reason="flaky")"""
   }

   test("the spec ref keeps the declared annotations, as in Kotest 6.3") {
      val annotations = listOf(Ignored("flaky"))
      SpecRef.Function({ IgnoredSpec() }, IgnoredSpec::class, "IgnoredSpec", annotations)
         .annotations shouldBe annotations
      SpecRef.Function({ IgnoredSpec() }, IgnoredSpec::class, "IgnoredSpec", annotations, emptyList(), emptyMap())
         .annotations shouldBe annotations
   }

   test("@EnabledIf uses the captured factory for its condition") {
      val ref = SpecRef.Function(
         { EnabledIfSpec() },
         EnabledIfSpec::class,
         "EnabledIfSpec",
         listOf(EnabledIf(NeverCondition::class)),
         inheritedAnnotations = emptyList(),
         factories = mapOf(NeverCondition::class to { NeverCondition() }),
      )
      run(ref).ignoredReason(EnabledIfSpec::class) shouldBe "Disabled by @EnabledIf (NeverCondition)"
   }

   test("@DisabledIf uses the captured factory for its condition") {
      val ref = SpecRef.Function(
         { DisabledIfSpec() },
         DisabledIfSpec::class,
         "DisabledIfSpec",
         listOf(DisabledIf(AlwaysCondition::class)),
         inheritedAnnotations = emptyList(),
         factories = mapOf(AlwaysCondition::class to { AlwaysCondition }),
      )
      run(ref).ignoredReason(DisabledIfSpec::class) shouldBe "Disabled by @DisabledIf (AlwaysCondition)"
   }

   test("@RequiresPlatform") {
      val others = Platform.entries.filter { it != platform }.toTypedArray()
      val ref = SpecRef.Function(
         { RequiresPlatformSpec() },
         RequiresPlatformSpec::class,
         "RequiresPlatformSpec",
         listOf(RequiresPlatform(*others)),
      )
      run(ref).ignoredReason(RequiresPlatformSpec::class) shouldBe "Requires platform ${others.joinToString(",")}"
   }

   test("@RequiresTag") {
      val ref = SpecRef.Function(
         { RequiresTagSpec() },
         RequiresTagSpec::class,
         "RequiresTagSpec",
         listOf(RequiresTag("Linux")),
      )
      run(ref).ignoredReason(RequiresTagSpec::class) shouldBe "Disabled by @RequiresTag (Linux)"
   }

   test("@Tags") {
      val ref = SpecRef.Function({ TaggedSpec() }, TaggedSpec::class, "TaggedSpec", listOf(Tags("Slow")))
      val collector = run(ref, tags = TagExpression("!Slow"))
      collector.specs[TaggedSpec::class].shouldBeIgnored()
   }

   test("inherited @Tags are only used with tag inheritance") {
      fun ref() = SpecRef.Function(
         { InheritedTagSpec() },
         InheritedTagSpec::class,
         "InheritedTagSpec",
         emptyList(),
         inheritedAnnotations = listOf(Tags("Slow")),
         factories = emptyMap(),
      )
      run(ref(), tags = TagExpression("!Slow")).result("inherited tag")!!.isSuccess.shouldBeTrue()

      val inheritance = object : AbstractProjectConfig() {
         override val tagInheritance = true
      }
      run(ref(), config = inheritance, tags = TagExpression("!Slow")).specs[InheritedTagSpec::class].shouldBeIgnored()
   }

   test("inherited annotations are used where the engine includes superclasses, eg @EnabledIf") {
      val ref = SpecRef.Function(
         { InheritedEnabledIfSpec() },
         InheritedEnabledIfSpec::class,
         "InheritedEnabledIfSpec",
         emptyList(),
         inheritedAnnotations = listOf(EnabledIf(NeverCondition::class)),
         factories = mapOf(NeverCondition::class to { NeverCondition() }),
      )
      run(ref).ignoredReason(InheritedEnabledIfSpec::class) shouldBe "Disabled by @EnabledIf (NeverCondition)"
   }

   test("inherited annotations are not used where the engine excludes superclasses, eg @Ignored") {
      val ref = SpecRef.Function(
         { InheritedIgnoredSpec() },
         InheritedIgnoredSpec::class,
         "InheritedIgnoredSpec",
         emptyList(),
         inheritedAnnotations = listOf(Ignored()),
         factories = emptyMap(),
      )
      run(ref).result("inherited ignored")!!.isSuccess.shouldBeTrue()
   }

   test("@ApplyExtension uses the captured factory for its extensions") {
      val ref = SpecRef.Function(
         { ApplyExtensionSpec() },
         ApplyExtensionSpec::class,
         "ApplyExtensionSpec",
         listOf(ApplyExtension(RecordingExtension::class)),
         inheritedAnnotations = emptyList(),
         factories = mapOf(RecordingExtension::class to { RecordingExtension() }),
      )
      run(ref).result("apply extension")!!.isSuccess.shouldBeTrue()
   }

   test("@Order") {
      val annotated = object : AbstractProjectConfig() {
         override val specExecutionOrder = SpecExecutionOrder.Annotated
      }
      val collector = run(
         SpecRef.Function({ UnorderedSpec() }, UnorderedSpec::class, "UnorderedSpec"),
         SpecRef.Function({ SecondSpec() }, SecondSpec::class, "SecondSpec", listOf(Order(2))),
         SpecRef.Function({ FirstSpec() }, FirstSpec::class, "FirstSpec", listOf(Order(1))),
         config = annotated,
      )
      collector.specs.keys.toList() shouldBe listOf(FirstSpec::class, SecondSpec::class, UnorderedSpec::class)
   }

   test("@DisplayName") {
      SpecRef.Function({ DisplayNameSpec() }, DisplayNameSpec::class, "DisplayNameSpec", listOf(DisplayName("pretty")))
      DefaultDisplayNameFormatter().format(DisplayNameSpec::class) shouldBe "pretty"
   }

   test("@Isolate and @Parallel") {
      SpecRef.Function({ IsolateSpec() }, IsolateSpec::class, "IsolateSpec", listOf(Isolate()))
      SpecRef.Function({ ParallelSpec() }, ParallelSpec::class, "ParallelSpec", emptyList(), listOf(Parallel()), emptyMap())
      IsolateSpec::class.isIsolate().shouldBeTrue()
      IsolateSpec::class.isParallel().shouldBeFalse()
      ParallelSpec::class.isParallel().shouldBeTrue()
   }

   test("@Parallel specs run one at a time off the JVM, as other specs do") {
      overlap.active = 0
      overlap.max = 0
      run(
         SpecRef.Function({ FirstParallelSpec() }, FirstParallelSpec::class, "FirstParallelSpec", listOf(Parallel())),
         SpecRef.Function({ SecondParallelSpec() }, SecondParallelSpec::class, "SecondParallelSpec", listOf(Parallel())),
      )
      if (platform != Platform.JVM) overlap.max shouldBe 1
   }
})

private object overlap {
   var active = 0
   var max = 0
}

/**
 * Records how many specs run at the same time.
 */
private abstract class OverlapSpec : FunSpec({
   test("overlap") {
      overlap.active++
      overlap.max = maxOf(overlap.max, overlap.active)
      kotlinx.coroutines.delay(100)
      overlap.active--
   }
})

private class FirstParallelSpec : OverlapSpec()
private class SecondParallelSpec : OverlapSpec()

private fun TestResult?.shouldBeIgnored() {
   (this is TestResult.Ignored).shouldBeTrue()
}

private class NeverCondition : Condition {
   override fun evaluate(kclass: KClass<out Spec>) = false
}

private object AlwaysCondition : Condition {
   override fun evaluate(kclass: KClass<out Spec>) = true
}

private val applied = mutableListOf<KClass<*>>()

private class RecordingExtension : BeforeSpecListener {
   override suspend fun beforeSpec(spec: Spec) {
      applied += spec::class
   }
}

private class IgnoredSpec : FunSpec({
   test("ignored") { error("boom") }
})

private class EnabledIfSpec : FunSpec({
   test("enabled if") { error("boom") }
})

private class DisabledIfSpec : FunSpec({
   test("disabled if") { error("boom") }
})

private class RequiresPlatformSpec : FunSpec({
   test("requires platform") { error("boom") }
})

private class RequiresTagSpec : FunSpec({
   test("requires tag") { error("boom") }
})

private class TaggedSpec : FunSpec({
   test("tagged") { error("boom") }
})

private class InheritedTagSpec : FunSpec({
   test("inherited tag") {}
})

private class InheritedEnabledIfSpec : FunSpec({
   test("inherited enabled if") { error("boom") }
})

private class InheritedIgnoredSpec : FunSpec({
   test("inherited ignored") {}
})

private class ApplyExtensionSpec : FunSpec({
   test("apply extension") { applied.contains(ApplyExtensionSpec::class).shouldBeTrue() }
})

private class FirstSpec : FunSpec({
   test("first") {}
})

private class SecondSpec : FunSpec({
   test("second") {}
})

private class UnorderedSpec : FunSpec({
   test("unordered") {}
})

private class DisplayNameSpec : FunSpec()

private class IsolateSpec : FunSpec()

private class ParallelSpec : FunSpec()
