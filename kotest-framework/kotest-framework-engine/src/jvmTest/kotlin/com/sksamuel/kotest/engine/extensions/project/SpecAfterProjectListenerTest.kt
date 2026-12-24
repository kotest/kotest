package com.sksamuel.kotest.engine.extensions.project

import io.kotest.core.annotation.Ignored
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.extensions.MountableExtension
import io.kotest.core.extensions.install
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.listeners.ContextAwareListener
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.SpecExecutionMode
import io.kotest.engine.extensions.ExtensionException
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

// see https://github.com/kotest/kotest/issues/6387 and https://github.com/kotest/kotest/issues/6406
class SpecAfterProjectListenerTest : FunSpec({

   test("an AfterProjectListener registered as an extension on a spec is invoked after the project") {
      val listener = CountingListener()

      val result = TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(spec("ExtensionSpec") { extension(listener) })
         .execute()

      result.errors.shouldBeEmpty()
      listener.afterProjects.get() shouldBe 1
   }

   test("an AfterProjectListener registered by overriding the spec's extensions is invoked after the project") {
      val listener = CountingListener()

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(
            SpecRef.Function(
               { OverridingExtensionsSpec(listener) },
               OverridingExtensionsSpec::class,
               "com.sksamuel.kotest.engine.extensions.project.OverridingExtensionsSpec",
            )
         )
         .execute()

      listener.afterProjects.get() shouldBe 1
   }

   test("an extension installed by several specs is invoked once") {
      val listener = CountingListener()

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs((1..5).map { i -> spec("InstallingSpec$i") { install(listener) } })
         .execute()

      listener.afterProjects.get() shouldBe 1
   }

   test("an extension installed by many concurrently constructed specs is invoked once") {
      val listener = CountingListener()

      TestEngineLauncher()
         .withNoOpListener()
         .withProjectConfig(object : AbstractProjectConfig() {
            override val specExecutionMode = SpecExecutionMode.Concurrent
         })
         .withSpecRefs((1..100).map { i -> spec("ConcurrentSpec$i") { install(listener) } })
         .execute()

      listener.afterProjects.get() shouldBe 1
   }

   test("an extension registered on a spec and in project config is invoked once") {
      val listener = CountingListener()

      TestEngineLauncher()
         .withNoOpListener()
         .withProjectConfig(object : AbstractProjectConfig() {
            override val extensions = listOf(listener)
         })
         .withSpecRefs(spec("ExtensionSpec") { extension(listener) })
         .execute()

      listener.afterProjects.get() shouldBe 1
   }

   test("an extension shared by several specs is invoked after every spec's afterProject block") {
      val events = CopyOnWriteArrayList<String>()
      val listener = object : AfterProjectListener {
         override suspend fun afterProject() {
            events += "extension"
         }
      }

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(
            spec("ASpec") {
               extension(listener)
               afterProject { events += "ASpec" }
            },
            spec("BSpec") {
               extension(listener)
               afterProject { events += "BSpec" }
            },
         )
         .execute()

      events.shouldContainExactly("ASpec", "BSpec", "extension")
   }

   test("the extension's other callbacks stay scoped to the specs that registered it") {
      val listener = CountingListener()

      TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(
            spec("ASpecWithTheExtension") { install(listener) },
            spec("BSpecWithoutTheExtension") {},
         )
         .execute()

      listener.beforeSpecs.shouldContainExactly("ASpecWithTheExtension")
      listener.afterProjects.get() shouldBe 1
   }

   test("an error in the extension's afterProject is reported with the spec that registered it") {
      val listener = object : AfterProjectListener {
         override suspend fun afterProject() = error("boom")
      }

      val result = TestEngineLauncher()
         .withNoOpListener()
         .withSpecRefs(spec("FailingSpec") { extension(listener) })
         .execute()

      result.errors shouldHaveSize 1
      val error = result.errors.single().shouldBeInstanceOf<ExtensionException.AfterProjectException>()
      error.t.message shouldBe "boom"
      error.listener.shouldBeInstanceOf<ContextAwareListener>().context shouldBe
         "com.sksamuel.kotest.engine.extensions.project.FailingSpec"
   }

   context("@ApplyExtension") {

      beforeTest {
         recordedEvents.clear()
      }

      test("an AfterProjectListener is invoked once, after all specs") {
         val result = TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(AAnnotatedSpec::class), SpecRef.Reference(ZPlainSpec::class))
            .execute()

         result.errors.shouldBeEmpty()
         // the listener's beforeSpec is only invoked for the annotated spec
         recordedEvents.shouldContainExactly(
            "beforeSpec AAnnotatedSpec",
            "test AAnnotatedSpec",
            "test ZPlainSpec",
            "afterProject",
         )
      }

      test("an object applied to several specs is invoked once") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(AObjectSpec::class), SpecRef.Reference(BObjectSpec::class))
            .execute()

         recordedEvents.shouldContainExactly("test AObjectSpec", "test BObjectSpec", "afterProject")
      }

      test("an object applied to many concurrently executed specs is invoked once") {
         TestEngineLauncher()
            .withNoOpListener()
            .withProjectConfig(object : AbstractProjectConfig() {
               override val specExecutionMode = SpecExecutionMode.Concurrent
            })
            .withSpecRefs((1..100).map { i ->
               SpecRef.Function(
                  { AObjectSpec() },
                  AObjectSpec::class,
                  "com.sksamuel.kotest.engine.extensions.project.ConcurrentObjectSpec$i",
               )
            })
            .execute()

         recordedEvents.count { it == "test AObjectSpec" } shouldBe 100
         recordedEvents.count { it == "afterProject" } shouldBe 1
      }

      test("an object that is also registered with extension and in project config is invoked once") {
         TestEngineLauncher()
            .withNoOpListener()
            .withProjectConfig(object : AbstractProjectConfig() {
               override val extensions = listOf(RecordingObjectListener)
            })
            .withSpecRefs(SpecRef.Reference(AObjectSpec::class), spec("ExtensionSpec") { extension(RecordingObjectListener) })
            .execute()

         recordedEvents.count { it == "afterProject" } shouldBe 1
      }

      test("a class applied to several specs is invoked once for each spec's instance") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(AAnnotatedSpec::class), SpecRef.Reference(BAnnotatedSpec::class))
            .execute()

         recordedEvents.takeLast(2).shouldContainExactly("afterProject", "afterProject")
         recordedEvents.count { it == "afterProject" } shouldBe 2
      }

      test("the listener is invoked once for a spec that is instantiated several times") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(InstancePerRootSpec::class))
            .execute()

         recordedEvents.count { it.startsWith("beforeSpec") } shouldBe 2
         recordedEvents.count { it == "afterProject" } shouldBe 1
      }

      test("the listener is invoked when the spec cannot be instantiated") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(FailingInstantiationSpec::class))
            .execute()

         recordedEvents.shouldContainExactly("afterProject")
      }

      test("the listener is not invoked when the spec is disabled") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(DisabledSpec::class))
            .execute()

         recordedEvents.shouldBeEmpty()
      }

      test("the listener is invoked after every spec's afterProject block") {
         TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(
               SpecRef.Reference(AObjectSpec::class),
               spec("BlockSpec") { afterProject { recordedEvents += "afterProject block" } },
            )
            .execute()

         recordedEvents.shouldContainExactly("test AObjectSpec", "afterProject block", "afterProject")
      }

      test("an error in the listener's afterProject is reported with the annotated spec") {
         val result = TestEngineLauncher()
            .withNoOpListener()
            .withSpecRefs(SpecRef.Reference(FailingListenerSpec::class))
            .execute()

         result.errors shouldHaveSize 1
         val error = result.errors.single().shouldBeInstanceOf<ExtensionException.AfterProjectException>()
         error.t.message shouldBe "boom"
         error.listener.shouldBeInstanceOf<ContextAwareListener>().context shouldBe
            "com.sksamuel.kotest.engine.extensions.project.FailingListenerSpec"
      }
   }
})

// extensions applied by annotation are instantiated by the engine, so they record what they saw here
private val recordedEvents = CopyOnWriteArrayList<String>()

internal class RecordingListener : AfterProjectListener, BeforeSpecListener {
   override suspend fun beforeSpec(spec: Spec) {
      recordedEvents += "beforeSpec ${spec::class.simpleName}"
   }

   override suspend fun afterProject() {
      recordedEvents += "afterProject"
   }
}

internal object RecordingObjectListener : AfterProjectListener {
   override suspend fun afterProject() {
      recordedEvents += "afterProject"
   }
}

internal class FailingListener : AfterProjectListener {
   override suspend fun afterProject() = error("boom")
}

@ApplyExtension(RecordingListener::class)
private class AAnnotatedSpec : FunSpec({
   test("a test") { recordedEvents += "test AAnnotatedSpec" }
})

@ApplyExtension(RecordingListener::class)
private class BAnnotatedSpec : FunSpec({
   test("a test") { recordedEvents += "test BAnnotatedSpec" }
})

private class ZPlainSpec : FunSpec({
   test("a test") { recordedEvents += "test ZPlainSpec" }
})

@ApplyExtension(RecordingObjectListener::class)
private class AObjectSpec : FunSpec({
   test("a test") { recordedEvents += "test AObjectSpec" }
})

@ApplyExtension(RecordingObjectListener::class)
private class BObjectSpec : FunSpec({
   test("a test") { recordedEvents += "test BObjectSpec" }
})

@ApplyExtension(RecordingListener::class)
private class InstancePerRootSpec : FunSpec({
   isolationMode = IsolationMode.InstancePerRoot
   test("a test") {}
   test("another test") {}
})

@ApplyExtension(RecordingListener::class)
private class FailingInstantiationSpec : FunSpec({
   error("cannot be instantiated")
})

@Ignored
@ApplyExtension(RecordingListener::class)
private class DisabledSpec : FunSpec({
   test("a test") {}
})

@ApplyExtension(FailingListener::class)
private class FailingListenerSpec : FunSpec({
   test("a test") {}
})

private class CountingListener : MountableExtension<Unit, Unit>, AfterProjectListener, BeforeSpecListener {
   val afterProjects = AtomicInteger(0)
   val beforeSpecs = CopyOnWriteArrayList<String>()

   override fun mount(configure: Unit.() -> Unit) {}

   override suspend fun afterProject() {
      afterProjects.incrementAndGet()
   }

   override suspend fun beforeSpec(spec: Spec) {
      beforeSpecs += (spec as NamedSpec).name
   }
}

private class OverridingExtensionsSpec(listener: CountingListener) : FunSpec() {
   override val extensions = listOf(listener)

   init {
      test("a test") {}
   }
}

private class NamedSpec(val name: String, body: NamedSpec.() -> Unit) : FunSpec() {
   init {
      body()
      test("a test") {}
   }
}

// the fqn is in this package, so Gradle's --tests filter, which also applies to the nested engine, keeps it
private fun spec(name: String, body: NamedSpec.() -> Unit): SpecRef =
   SpecRef.Function({ NamedSpec(name, body) }, NamedSpec::class, "com.sksamuel.kotest.engine.extensions.project.$name")
