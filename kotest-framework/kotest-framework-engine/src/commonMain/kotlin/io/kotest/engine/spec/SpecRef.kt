package io.kotest.engine.spec

import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.spec.AbstractSpec
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecRef
import io.kotest.engine.config.ProjectConfigResolver
import io.kotest.engine.extensions.ExtensionRegistry
import io.kotest.engine.extensions.SpecAfterProjectListener
import io.kotest.engine.extensions.unwrapSpecListener
import io.kotest.engine.flatMap
import kotlin.reflect.KClass

/**
 * Returns instances of the [Spec] represented by this [SpecRef], handling lifecycle extension points,
 * and sealing the spec if it is a [AbstractSpec].
 */
internal class SpecRefInflator(
   private val registry: ExtensionRegistry,
   private val projectConfigRegistry: ProjectConfigResolver,
   private val extensions: SpecExtensions,
) {

   /**
    * Creates an instance of the given [SpecRef], notifies users of the instantiation event
    * or instantiation failure, and returns a Result with the error or spec.
    *
    * After this method is invoked, the spec is sealed, so no further configuration or root tests can be added.
    */
   internal suspend fun inflate(ref: SpecRef): Result<Spec> {
      val instance = when (ref) {
         is SpecRef.Reference -> instantiate(ref.kclass, registry, projectConfigRegistry)
         is SpecRef.Function -> Result.success(ref.f())
      }
      return instance
         .onFailure { extensions.specInstantiationError(ref.kclass, it) }
         .flatMap { spec -> extensions.specInstantiated(spec).map { spec } }
         .onSuccess { spec ->
            // any spec level AfterProjectListener extensions should now be added to the global registry
            spec.afterProjectListeners().forEach { registry.add(it) }
            promoteAfterProjectExtensions(spec, ref.fqn)
            // seal the spec to detect adding root tests after execution has started
            if (spec is AbstractSpec) {
               spec.sealed = true
            }
         }
   }

   /**
    * Adds the afterProject callback of every [AfterProjectListener] extension registered on the spec, either by
    * overriding [Spec.extensions] or through `extension` / `install`, to the global registry, wrapped so that the
    * extension's other callbacks stay scoped to the spec.
    *
    * An instance already added, by this or another spec, is skipped. Specs are inflated concurrently, so two specs
    * can still both add the same instance; [io.kotest.engine.extensions.ProjectExtensions.afterProject] invokes each
    * instance once regardless.
    */
   private fun promoteAfterProjectExtensions(spec: Spec, specName: String) {
      (spec.extensions + spec.extensions()).filterIsInstance<AfterProjectListener>().forEach { ext ->
         val added = registry.all().any { it is AfterProjectListener && it.unwrapSpecListener() === ext }
         if (!added) registry.add(SpecAfterProjectListener(ext, specName))
      }
   }
}

/**
 * Instantiates a [Spec] reflectively from the given [KClass].
 */
internal expect suspend fun instantiate(
   kclass: KClass<*>,
   registry: ExtensionRegistry,
   projectConfigRegistry: ProjectConfigResolver
): Result<Spec>
