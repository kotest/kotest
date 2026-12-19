package io.kotest.extensions.testcontainers

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.kotest.core.extensions.LazyMaterialized
import io.kotest.core.extensions.LazyMountableExtension
import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Spec
import io.kotest.extensions.testcontainers.options.ContainerExtensionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.testcontainers.containers.JdbcDatabaseContainer
import javax.sql.DataSource

/**
 * A Kotest [LazyMountableExtension] for [JdbcDatabaseContainer]s that are shared by every spec that installs it, and
 * closed after the test suite has completed.
 *
 * Like [JdbcDatabaseContainerProjectExtension], it materializes a pooled [HikariDataSource] attached to the database,
 * which can be configured in the install's configure block.
 *
 * Unlike [JdbcDatabaseContainerProjectExtension], installing it does not start the container. It is started once, the
 * first time a spec that installed it is about to run its tests, or the first time [LazyMaterialized.get] is called.
 * Specs that need the database while another spec is starting it suspend until it has started, instead of each
 * blocking a thread for the whole startup, so prefer this extension when specs run concurrently.
 *
 * The configure block of the first install is applied to the pool.
 *
 * @param container the specific test container type
 * @param onStart a callback that is invoked once, after the container is started and the pool created
 */
class LazyJdbcDatabaseContainerProjectExtension(
   private val container: JdbcDatabaseContainer<*>,
   private val config: ContainerExtensionConfig = ContainerExtensionConfig(),
   private val onStart: (DataSource) -> Unit = { },
) : LazyMountableExtension<HikariConfig, DataSource>, BeforeSpecListener, AfterProjectListener {

   private val startup = SharedStartup { configure ->
      container.start()
      container.followOutputUnowned(config.logConsumer)
      val hikari = HikariConfig()
      hikari.jdbcUrl = container.jdbcUrl
      hikari.username = container.username
      hikari.password = container.password
      hikari.useUnownedPoolThreads()
      hikari.configure()
      val ds = HikariDataSource(hikari)
      onStart(ds)
      ds
   }

   private val materialized = object : LazyMaterialized<DataSource> {
      override suspend fun get(): DataSource = startup.get()
   }

   override fun mount(configure: HikariConfig.() -> Unit): LazyMaterialized<DataSource> {
      startup.register(configure)
      return materialized
   }

   override suspend fun beforeSpec(spec: Spec) {
      startup.get()
   }

   override suspend fun afterProject() {
      if (startup.attempted) {
         runInterruptible(Dispatchers.IO) {
            startup.getOrNull()?.close()
            container.stop()
         }
      }
   }
}
