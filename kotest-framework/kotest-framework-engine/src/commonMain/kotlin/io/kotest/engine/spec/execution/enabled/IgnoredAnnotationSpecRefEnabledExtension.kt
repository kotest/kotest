package io.kotest.engine.spec.execution.enabled

import io.kotest.common.reflection.annotation
import io.kotest.common.syspropOrEnv
import io.kotest.core.Logger
import io.kotest.core.annotation.Ignored
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.name
import io.kotest.engine.config.KotestEngineProperties
import io.kotest.engine.spec.specAnnotation

/**
 * Skips any spec marked with the [Ignored] annotation.
 */
internal object IgnoredAnnotationSpecRefEnabledExtension : SpecRefEnabledExtension {

   private val logger = Logger(IgnoredAnnotationSpecRefEnabledExtension::class)

   override fun isEnabled(ref: SpecRef): EnabledOrDisabled {
      if (syspropOrEnv(KotestEngineProperties.KOTEST_TEST_ENABLED_OVERRIDE) == "true") return EnabledOrDisabled.Enabled
      val annotation = ref.kclass.specAnnotation<Ignored>()
      logger.log { Pair(ref.name(), "@Ignored == $annotation") }
      return if (annotation == null) {
         EnabledOrDisabled.Enabled
      } else {
         val reason = annotation.reason.let {
            if (it.isBlank())
               "Disabled by @Ignored"
            else
               """Disabled by @Ignored(reason="$it")"""
         }
         EnabledOrDisabled.Disabled(reason)
      }
   }
}
