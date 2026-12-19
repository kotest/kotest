package com.sksamuel.kotest.engine.extensions.project

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.MountableExtension
import io.kotest.core.extensions.install
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.listeners.ContextAwareListener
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

// see https://github.com/kotest/kotest/issues/6387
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
