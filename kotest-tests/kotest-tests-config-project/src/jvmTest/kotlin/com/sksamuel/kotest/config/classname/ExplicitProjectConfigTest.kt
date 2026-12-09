package com.sksamuel.kotest.config.classname

import io.kotest.core.annotation.Description
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.NoopTestEngineListener
import io.kotest.matchers.shouldBe
import java.util.concurrent.atomic.AtomicInteger

@Description("Tests that a config given to the launcher takes precedence over the one found on the classpath")
class ExplicitProjectConfigTest : FunSpec() {
   init {
      test("a config given with withProjectConfig overrides the project config found on the classpath") {
         explicitInvocations.set(0)
         TestEngineLauncher()
            .withListener(NoopTestEngineListener)
            .withProjectConfig(object : AbstractProjectConfig() {
               override val invocations = 2
            })
            .withSpecRefs(SpecRef.Reference(CountsInvocationsTest::class))
            .execute()
         // the classpath io.kotest.provided.ProjectConfig sets 5 invocations
         explicitInvocations.get() shouldBe 2
      }
   }
}

private val explicitInvocations = AtomicInteger(0)

private class CountsInvocationsTest : FunSpec({
   test("counts") {
      explicitInvocations.incrementAndGet()
   }
})
