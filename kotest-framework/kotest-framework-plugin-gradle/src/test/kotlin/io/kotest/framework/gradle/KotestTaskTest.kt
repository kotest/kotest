package io.kotest.framework.gradle

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

class KotestTaskTest : FunSpec({

   // the sample projects are deleted when the spec is done
   afterSpec {
      tempDirs.forEach { it.deleteRecursively() }
      tempDirs.clear()
   }

   // a Kotlin JVM project that applies the plugin, with the given configuration of the kotest extension
   fun sample(kotestConfiguration: String): File {
      val projectDir = Files.createTempDirectory("kotest-task").toFile()
      tempDirs.add(projectDir)
      projectDir.resolve("settings.gradle.kts").writeText("""rootProject.name = "sample"""")
      projectDir.resolve("build.gradle.kts").writeText(
         """
         plugins {
            kotlin("jvm")
            id("io.kotest")
         }

         $kotestConfiguration
         """.trimIndent()
      )
      return projectDir
   }

   fun runKotestTask(projectDir: File): TaskOutcome? = GradleRunner.create()
      .withProjectDir(projectDir)
      .withPluginClasspath()
      .withArguments(KotestPlugin.KOTEST_TASK_NAME)
      .build()
      .task(":${KotestPlugin.KOTEST_TASK_NAME}")?.outcome

   // see https://github.com/kotest/kotest/issues/6326
   test("the kotest task is skipped when customGradleTask is not set") {
      runKotestTask(sample("")) shouldBe TaskOutcome.SKIPPED
   }

   test("the kotest task is skipped when customGradleTask is false") {
      runKotestTask(sample("kotest { customGradleTask.set(false) }")) shouldBe TaskOutcome.SKIPPED
   }
}) {
   companion object {
      // shared across the spec instances, one per test
      private val tempDirs = CopyOnWriteArrayList<File>()
   }
}
