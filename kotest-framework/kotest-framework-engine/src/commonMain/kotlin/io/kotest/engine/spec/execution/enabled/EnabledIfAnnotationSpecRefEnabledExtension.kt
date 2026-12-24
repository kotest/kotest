package io.kotest.engine.spec.execution.enabled

import io.kotest.common.reflection.IncludingAnnotations
import io.kotest.common.reflection.IncludingSuperclasses
import io.kotest.common.syspropOrEnv
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.spec.SpecRef
import io.kotest.engine.config.KotestEngineProperties
import io.kotest.engine.spec.newInstance
import io.kotest.engine.spec.specAnnotation

/**
 * Evaluates any spec annotated with [EnabledIf] to check if it should be executed.
 */
internal object EnabledIfAnnotationSpecRefEnabledExtension : SpecRefEnabledExtension {

   override fun isEnabled(ref: SpecRef): EnabledOrDisabled {
      if (syspropOrEnv(KotestEngineProperties.KOTEST_TEST_ENABLED_OVERRIDE) == "true") return EnabledOrDisabled.Enabled

      val condition = ref.kclass
         .specAnnotation<EnabledIf>(IncludingAnnotations, IncludingSuperclasses)
         ?.condition
         ?.let { newInstance(it) }

      if (condition == null) return EnabledOrDisabled.Enabled

      val result = condition.evaluate(ref.kclass)
      return if (result) {
         EnabledOrDisabled.Enabled
      } else {
         EnabledOrDisabled.Disabled("Disabled by @EnabledIf (${condition::class.simpleName})")
      }
   }
}
