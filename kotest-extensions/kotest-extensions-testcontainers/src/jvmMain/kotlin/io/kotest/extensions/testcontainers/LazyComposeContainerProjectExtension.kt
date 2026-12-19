package io.kotest.extensions.testcontainers

import io.kotest.core.extensions.LazyMaterialized
import io.kotest.core.extensions.LazyMountableExtension
import io.kotest.core.listeners.AfterProjectListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.testcontainers.containers.ComposeContainer
import java.io.File

/**
 * A Kotest [LazyMountableExtension] for [ComposeContainer]s that are shared by every spec that installs it, and
 * closed after the test suite has completed.
 *
 * Unlike [ComposeContainerProjectExtension], installing it does not start the containers. They are started once, the
 * first time [LazyMaterialized.get] is called, so a run in which no test needs them never starts them.
 * Specs that need the containers while another spec is starting them suspend until they have started, instead of
 * each blocking a thread for the whole startup, so prefer this extension when specs run concurrently.
 *
 * Starting the containers happens inside the first test or callback that calls [LazyMaterialized.get], so it counts towards
 * that test's duration and timeout.
 *
 * The configure block of the first install is applied before the containers are started.
 *
 * @param container the specific test container type
 * @param onStart a callback that is invoked once, after the containers are started
 */
class LazyComposeContainerProjectExtension(
   private val container: ComposeContainer,
   private val onStart: (ComposeContainer) -> Unit = {},
) : LazyMountableExtension<ComposeContainer, ComposeContainer>, AfterProjectListener {

   companion object {
      fun fromResource(resource: String): LazyComposeContainerProjectExtension {
         val file = this::class.java.classLoader.getResource(resource) ?: error("Resource not found: $resource")
         return LazyComposeContainerProjectExtension(ComposeContainer(File(file.path)))
      }
   }

   private val startup = SharedStartup { configure ->
      configure(container)
      container.start()
      onStart(container)
      container
   }

   private val materialized = object : LazyMaterialized<ComposeContainer> {
      override suspend fun get(): ComposeContainer = startup.get()
   }

   override fun mount(configure: ComposeContainer.() -> Unit): LazyMaterialized<ComposeContainer> {
      startup.register(configure)
      return materialized
   }

   override suspend fun afterProject() {
      if (startup.attempted) {
         runInterruptible(Dispatchers.IO) {
            container.stop()
         }
      }
   }
}
