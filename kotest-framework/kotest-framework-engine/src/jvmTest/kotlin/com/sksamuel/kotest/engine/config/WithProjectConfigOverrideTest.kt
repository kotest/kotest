package com.sksamuel.kotest.engine.config

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldInclude

class WithProjectConfigOverrideSpec : FunSpec({
   test("classpath config precedence") {
      1 shouldBe 2
      3 shouldBe 4
   }
})

/**
 * https://github.com/kotest/kotest/issues/6303
 *
 * [TestEngineLauncher.withProjectConfig] documents that the given config "will override
 * any existing project config", but on the JVM the config found on the classpath
 * (here [io.kotest.provided.ProjectConfig]) took precedence and the given config was
 * silently ignored.
 *
 * [WithProjectConfigOverrideSpec] contains a failing test with two failing assertions, so
 * when the given config applies (globalAssertSoftly) both are reported, while a plain
 * failure reports only the first one.
 */
class WithProjectConfigOverrideTest : FunSpec({
   test("withProjectConfig should override a project config found on the classpath") {
      val collector = CollectingTestEngineListener()
      val given = object : AbstractProjectConfig() {
         override val globalAssertSoftly = true
      }
      TestEngineLauncher()
         .withListener(collector)
         .withProjectConfig(given)
         .withSpecRefs(SpecRef.Reference(WithProjectConfigOverrideSpec::class))
         .withoutEnvFilters() // do not inherit the outer engine's env based filters
         .execute()
      collector.result("classpath config precedence")!!.isFailure shouldBe true
      collector.result("classpath config precedence")!!.errorOrNull!!.message shouldInclude "1)"
      collector.result("classpath config precedence")!!.errorOrNull!!.message shouldInclude "2)"
   }
})
