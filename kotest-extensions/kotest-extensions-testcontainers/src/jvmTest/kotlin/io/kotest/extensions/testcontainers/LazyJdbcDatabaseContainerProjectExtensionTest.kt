@file:Suppress("SqlResolve")

package io.kotest.extensions.testcontainers

import com.zaxxer.hikari.HikariDataSource
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.extensions.install
import io.kotest.core.spec.Order
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.testcontainers.mysql.MySQLContainer

private val mysql = MySQLContainer("mysql:8.0.26").apply {
   withInitScript("init.sql")
   startupAttempts = 1
   withUrlParam("connectionTimeZone", "Z")
   withUrlParam("zeroDateTimeBehavior", "convertToNull")
}

private val extension = LazyJdbcDatabaseContainerProjectExtension(mysql)

@EnabledIf(LinuxOnlyGithubCondition::class)
@Order(7)
class LazyJdbcDatabaseContainerProjectExtensionTest1 : FunSpec() {
   init {

      val ds = install(extension) {
         maximumPoolSize = 3
      }

      test("the container is started before the spec's tests run, with the install's pool configuration") {
         mysql.isRunning shouldBe true
         ds.get().shouldBeInstanceOf<HikariDataSource>().maximumPoolSize shouldBe 3
      }

      test("should initialize once per module") {
         ds.get().connection.use {
            it.createStatement().executeUpdate("INSERT INTO hashtags(tag) VALUES ('foo')")
            val rs = it.createStatement().executeQuery("SELECT count(*) FROM hashtags")
            rs.next()
            rs.getLong(1) shouldBe 2
         }
      }
   }
}

@EnabledIf(LinuxOnlyGithubCondition::class)
@Order(8)
class LazyJdbcDatabaseContainerProjectExtensionTest2 : FunSpec() {
   init {

      val ds = install(extension)

      // if this created another container, it would not have the value we inserted in the earlier spec
      test("another spec should use the same project level container") {
         ds.get().connection.use {
            val rs = it.createStatement().executeQuery("SELECT count(*) FROM hashtags")
            rs.next()
            rs.getLong(1) shouldBe 2
         }
      }
   }
}
