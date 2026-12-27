package com.sksamuel.kotest.engine.spec.execution

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withTests
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.extensions.ExtensionException
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.concurrent.atomic.AtomicInteger
import kotlin.reflect.KClass

/**
 * A beforeSpec or afterSpec failure must fail the spec in InstancePerRoot and InstancePerTest mode,
 * even if it happens in an instance created after the first one.
 */
@Suppress("DEPRECATION")
class BeforeAfterSpecFailureIsolationModeTest : FunSpec() {

   init {

      beforeEach {
         instances.set(0)
      }

      context("beforeSpec failure in a later instance should fail the spec and not stop other root tests") {
         withTests(IsolationMode.InstancePerRoot, IsolationMode.InstancePerTest) { mode ->
            val listener = execute(BeforeSpecFailsInSecondInstance::class, mode)
            listener.specs.values.single().errorOrNull.shouldBeInstanceOf<ExtensionException.BeforeSpecException>()
            listener.tests.keys.map { it.name.name } shouldContainExactlyInAnyOrder listOf("a", "c")
            listener.result("c")?.isSuccess shouldBe true
         }
      }

      context("afterSpec failure in a later instance should fail the spec and not stop other root tests") {
         withTests(IsolationMode.InstancePerRoot, IsolationMode.InstancePerTest) { mode ->
            val listener = execute(AfterSpecFailsInSecondInstance::class, mode)
            listener.specs.values.single().errorOrNull.shouldBeInstanceOf<ExtensionException.AfterSpecException>()
            listener.tests.keys.map { it.name.name } shouldContainExactlyInAnyOrder listOf("a", "b", "c")
            listener.result("c")?.isSuccess shouldBe true
         }
      }
   }
}

private val instances = AtomicInteger()

private suspend fun execute(kclass: KClass<out Spec>, mode: IsolationMode): CollectingTestEngineListener {
   val listener = CollectingTestEngineListener()
   // the specs under test must run even when this test class was selected by a filter
   TestEngineLauncher().withoutEnvFilters()
      .withListener(listener)
      .withSpecRefs(SpecRef.Reference(kclass))
      .withProjectConfig(object : AbstractProjectConfig() {
         override val isolationMode = mode
      })
      .execute()
   return listener
}

private class BeforeSpecFailsInSecondInstance : FunSpec() {
   override suspend fun beforeSpec(spec: Spec) {
      if (instances.incrementAndGet() == 2) error("boom")
   }

   init {
      test("a") {}
      test("b") {}
      test("c") {}
   }
}

private class AfterSpecFailsInSecondInstance : FunSpec() {
   private var instance = 0

   override suspend fun beforeSpec(spec: Spec) {
      instance = instances.incrementAndGet()
   }

   override suspend fun afterSpec(spec: Spec) {
      if (instance == 2) error("boom")
   }

   init {
      test("a") {}
      test("b") {}
      test("c") {}
   }
}
