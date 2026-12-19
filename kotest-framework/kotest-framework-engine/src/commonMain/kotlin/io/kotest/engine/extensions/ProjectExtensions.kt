package io.kotest.engine.extensions

import io.kotest.core.Logger
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.BeforeProjectListener
import io.kotest.engine.config.ProjectConfigResolver

internal class ProjectExtensions(private val projectConfigResolver: ProjectConfigResolver) {

   private val logger = Logger(ProjectExtensions::class)

   /**
    * Executes all [BeforeProjectListener]s, returning any exceptions that occur.
    */
   suspend fun beforeProject(): List<ExtensionException.BeforeProjectException> {
      val extensions = projectConfigResolver.extensions().filterIsInstance<BeforeProjectListener>()
      if (extensions.isEmpty()) return emptyList()
      logger.log { "Invoking ${extensions.size} BeforeProjectListeners" }
      return extensions.mapNotNull { ext ->
         try {
            ext.beforeProject()
            null
         } catch (t: Throwable) {
            ExtensionException.BeforeProjectException(t, ext)
         }
      }
   }

   /**
    * Executes all [AfterProjectListener]s, returning any exceptions that occur.
    */
   suspend fun afterProject(): List<ExtensionException.AfterProjectException> {
      // extensions registered on a spec run last, as they may own resources that the other callbacks still use
      val extensions = projectConfigResolver.extensions()
         .filterIsInstance<AfterProjectListener>()
         .distinctByDelegate()
         .sortedBy { it is SpecAfterProjectListener }
      if (extensions.isEmpty()) return emptyList()
      logger.log { "Invoking ${extensions.size} AfterProjectListeners" }
      return extensions.mapNotNull { ext ->
         try {
            ext.afterProject()
            null
         } catch (t: Throwable) {
            ExtensionException.AfterProjectException(t, ext)
         }
      }
   }

   /**
    * Keeps one listener per instance whose callback is invoked, so an extension registered by several specs, or by
    * a spec and project config, runs once. Compared by identity, as two distinct instances that are equal are still
    * two listeners.
    */
   private fun List<AfterProjectListener>.distinctByDelegate(): List<AfterProjectListener> {
      val seen = mutableListOf<AfterProjectListener>()
      return filter { listener ->
         val delegate = listener.unwrapSpecListener()
         if (seen.any { it === delegate }) false else {
            seen += delegate
            true
         }
      }
   }
}
