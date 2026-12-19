package io.kotest.extensions.testcontainers

import io.kotest.core.extensions.LazyMaterialized
import io.kotest.core.extensions.LazyMountableExtension
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Spec
import io.kotest.extensions.testcontainers.options.ContainerExtensionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.testcontainers.containers.GenericContainer

/**
 * A Kotest [LazyMountableExtension] for [GenericContainer]s that are shared by every spec that installs it, and
 * closed after the test suite has completed.
 *
 * Unlike [TestContainerProjectExtension], installing it does not start the container. It is started once, the first
 * time a spec that installed it is about to run its tests, or the first time [LazyMaterialized.get] is called.
 * Specs that need the container while another spec is starting it suspend until it has started, instead of each
 * blocking a thread for the whole startup, so prefer this extension when specs run concurrently.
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
) : LazyMountableExtension<T, T>, BeforeSpecListener, AfterProjectListener {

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

   override suspend fun beforeSpec(spec: Spec) {
      startup.get()
   }

   override suspend fun afterProject() {
      if (startup.attempted) {
         withContext(Dispatchers.IO) {
            container.stop()
         }
      }
   }
}
