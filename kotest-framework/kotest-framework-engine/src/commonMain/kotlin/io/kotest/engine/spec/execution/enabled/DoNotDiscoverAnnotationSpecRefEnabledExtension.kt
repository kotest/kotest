package io.kotest.engine.spec.execution.enabled

import io.kotest.common.syspropOrEnv
import io.kotest.core.LogLine
import io.kotest.core.Logger
import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.descriptor
import io.kotest.engine.config.KotestEngineProperties
import io.kotest.engine.config.ProjectConfigResolver
import io.kotest.engine.extensions.filter.ExplicitSpecSelector
import io.kotest.engine.spec.specAnnotation

/**
 * Skips any spec marked with [DoNotDiscover] unless an [ExplicitSpecSelector] reports that
 * the spec was selected explicitly by name.
 *
 * On the JVM the annotation is read via reflection. On other platforms it is read from the annotations
 * captured at compile time by the Kotest symbol processor (see [io.kotest.engine.spec.CapturedAnnotations]).
 */
internal class DoNotDiscoverAnnotationSpecRefEnabledExtension(
   private val projectConfigResolver: ProjectConfigResolver,
) : SpecRefEnabledExtension {

   private val logger = Logger<DoNotDiscoverAnnotationSpecRefEnabledExtension>()

   override fun isEnabled(ref: SpecRef): EnabledOrDisabled {
      if (syspropOrEnv(KotestEngineProperties.KOTEST_TEST_ENABLED_OVERRIDE) == "true") return EnabledOrDisabled.Enabled
      if (ref.kclass.specAnnotation<DoNotDiscover>() == null) return EnabledOrDisabled.Enabled

      val spec = ref.descriptor()
      val selected = projectConfigResolver.extensions()
         .filterIsInstance<ExplicitSpecSelector>()
         .any { it.isExplicitlySelected(spec) }
      logger.log { LogLine(ref.fqn, "@DoNotDiscover explicitly selected == $selected") }

      return if (selected) EnabledOrDisabled.Enabled else EnabledOrDisabled.Disabled(REASON)
   }

   companion object {
      internal const val REASON = "Disabled by @DoNotDiscover (select the spec by its fully qualified name to run it)"
   }
}
