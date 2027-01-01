package io.kotest.extensions.testcontainers

import io.kotest.core.extensions.LazyMaterialized
import io.kotest.core.extensions.LazyMountableExtension
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.extensions.testcontainers.options.ContainerExtensionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.testcontainers.containers.GenericContainer

/**
 * A Kotest [LazyMountableExtension] for [GenericContainer]s that are shared by every spec that installs it, and
 * closed after the test suite has completed.
 *
 * Unlike [TestContainerProjectExtension], installing it does not start the container. It is started once, the first
 * time [LazyMaterialized.get] is called, so a run in which no test needs the container never starts it.
 * Specs that need the container while another spec is starting it suspend until it has started, instead of each
 * blocking a thread for the whole startup, so prefer this extension when specs run concurrently.
 *
 * Starting the container happens inside the first test or callback that calls [LazyMaterialized.get], so it counts towards
 * that test's duration and timeout.
 *
 * ```
 * class MySpec : FunSpec() {
 *    init {
 *       val redis = install(LazyTestContainerProjectExtension(GenericContainer("redis:7-alpine"))) {
 *          withExposedPorts(6379)
 *       }
 *       test("uses redis") {
 *          val container = redis.get()
 *          // container.host, container.firstMappedPort
 *       }
 *    }
 * }
 * ```
 *
 * The configure block of the first install is applied to the container before it is started.
 *
 * @param container the specific test container type
 * @param onStart a callback that is invoked once, after the container is started
 */
class LazyTestContainerProjectExtension<T : GenericContainer<*>>(
   private val container: T,
   private val config: ContainerExtensionConfig = ContainerExtensionConfig(),
   private val onStart: (T) -> Unit = {},
) : LazyMountableExtension<T, T>, AfterProjectListener {

   private val startup = SharedStartup { configure ->
      configure(container)
      container.start()
      onStart(container)
      container.followOutputUnowned(config.logConsumer)
      container
   }

   private val materialized = object : LazyMaterialized<T> {
      override suspend fun get(): T = startup.get()
   }

   override fun mount(configure: T.() -> Unit): LazyMaterialized<T> {
      startup.register(configure)
      return materialized
   }

   override suspend fun afterProject() {
      if (startup.attempted) {
         withContext(Dispatchers.IO) {
            container.stop()
         }
      }
   }
}
