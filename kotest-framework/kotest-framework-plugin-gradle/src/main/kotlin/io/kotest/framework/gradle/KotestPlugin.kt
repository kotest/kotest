package io.kotest.framework.gradle

import io.kotest.common.ExperimentalKotest
import io.kotest.framework.gradle.TestLauncherArgsJavaExecConfiguration.Companion.LAUNCHER_MAIN_CLASS
import io.kotest.framework.gradle.tasks.KotestAndroidTask
import io.kotest.framework.gradle.tasks.KotestAndroidTask.Companion.ARTIFACT_TYPE
import io.kotest.framework.gradle.tasks.KotestAndroidTask.Companion.TYPE_CLASSES_JAR
import io.kotest.framework.gradle.tasks.KotestJvmTask
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.Directory
import org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter
import org.gradle.api.plugins.JavaBasePlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.plugins.jvm.JvmTestSuite
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.StopExecutionException
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.Test
import org.gradle.testing.base.TestingExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.get
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinAndroidPluginWrapper
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinMultiplatformPluginWrapper
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinPluginWrapper
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinAndroidTarget
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest
import org.jetbrains.kotlin.gradle.targets.jvm.tasks.KotlinJvmTest
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jetbrains.kotlin.powerassert.gradle.PowerAssertGradleExtension
import java.util.Properties

@Suppress("unused")
abstract class KotestPlugin : Plugin<Project> {

   companion object {
      internal const val TASK_DESCRIPTION = "Runs kotest tests"
      internal const val TESTS_DIR_NAME = "test-results"
      internal const val JVM_KOTEST_NAME = "jvmKotest"
      internal const val JVM_TEST_NAME = "jvmTest"
      internal const val JS_TEST_TASK_NAME = "jsTest"
      internal const val WASM_JS_TEST_TASK_NAME = "wasmJsTest"
      internal const val KOTEST_TASK_NAME = "kotest"
      internal const val KSP_PLUGIN_ID = "com.google.devtools.ksp"
      internal const val KSP_JS_SOURCESET = "kspJsTest"
      internal const val KSP_WASM_JS_SOURCESET = "kspWasmJsTest"
      internal const val KSP_WASM_WASI_SOURCESET = "kspWasmWasiTest"
      internal const val TEST_TASK_NAME = "test"
      internal const val ANDROID_UNIT_TEST_SUFFIX = "UnitTest"
      internal const val KOTEST_INCLUDE_PROPERTY = "kotest.include"
      internal const val GRADLE_EXTENSION_NAME = "kotest"
      private val unsupportedTargets = listOf("metadata")

      internal const val KOTEST_INCLUDE_PATTERN = "KOTEST_INCLUDE_PATTERN"
      internal const val KOTEST_SHOW_IGNORE_REASONS = "KOTEST_SHOW_IGNORE_REASONS"
      internal const val KOTEST_TRUNCATE_TEST_NAMES = "KOTEST_TRUNCATE_TEST_NAMES"
      internal const val IDEA_ACTIVE_ENV = "IDEA_ACTIVE"
      internal const val IDEA_ACTIVE_SYSPROP = "idea.active"
      internal const val FAIL_ON_NO_DISCOVERED_TESTS = "failOnNoDiscoveredTests"
      internal const val JVM_TEST_SUITE = "JVM_TEST_SUITE"

      // the com.android.kotlin.multiplatform.library plugin hosts the unit tests of its android
      // target in the hostTest compilation, run by the androidHostTest task
      internal const val HOST_TEST_COMPILATION = "hostTest"
      internal const val ANDROID_HOST_TEST_TASK_NAME = "androidHostTest"
      internal const val KOTEST_ANDROID_HOST_TEST_NAME = "kotestAndroidHostTest"

      const val POWER_ASSERT_PLUGIN_ID = "org.jetbrains.kotlin.plugin.power-assert"
   }

   private val kotestVersion = System.getenv("KOTEST_DEV_KSP_VERSION") ?: version()

   @OptIn(ExperimentalKotest::class)
   override fun apply(project: Project) {

      val extension = project.extensions.create(GRADLE_EXTENSION_NAME, KotestGradleExtension::class.java)
      extension.kotestVersion.value(kotestVersion).disallowChanges()

      project.tasks.register(KOTEST_TASK_NAME) {
         onlyIf { extension.customGradleTask.getOrElse(false) }
         group = JavaBasePlugin.VERIFICATION_GROUP
         description = TASK_DESCRIPTION
      }

      // configures standalone Kotlin JVM projects
      handleKotlinJvm(project, extension)

      // propagates the Gradle JvmTestSuite name to the test process as an environment variable
      handleJvmTestSuites(project)

      configureAlwaysRerun(project, extension.alwaysRerunTests)

      // configure Kotlin Android projects when it is not a multiplatform project
      handleAndroid(project, extension)

      // configures Kotlin multiplatform projects
      handleMultiplatform(project, extension)

      project.afterEvaluate {
         configurePowerAssert(project, extension.enablePowerAssert)
      }

      project.gradle.taskGraph.whenReady {
         project.tasks.withType(AbstractTestTask::class.java).configureEach {
            decorateGradleTestTask(project, extension, this)
         }
      }
   }

   @OptIn(ExperimentalKotlinGradlePluginApi::class)
   private fun configurePowerAssert(project: Project, enablePowerAssert: Property<Boolean>) {
      if (!enablePowerAssert.getOrElse(false)) return

      // apply the power assert plugin, won't matter if already applied
      project.pluginManager.apply(POWER_ASSERT_PLUGIN_ID)

      // then configure it
      project.pluginManager.withPlugin(POWER_ASSERT_PLUGIN_ID) {
         project.extensions.configure(PowerAssertGradleExtension::class.java) {
            // we can add new functions to this later without requiring users to make changes
            functions.add("io.kotest.matchers.shouldBe")
            functions.add("io.kotest.matchers.shouldNotBe")
            functions.add("io.kotest.matchers.booleans.shouldBeTrue")
            functions.add("io.kotest.matchers.booleans.shouldBeFalse")
         }

         // we add the assertions library for users to simplify configuration
         // if it already exists, it won't matter, Gradle will handle it
         project.configurations.filter { it.name == "commonTestImplementation" }.forEach {
            it.dependencies.add(
               project.dependencies.create("io.kotest:kotest-assertions-core:$kotestVersion")
            )
         }
      }
   }

   private fun configureAlwaysRerun(project: Project, alwaysRerunTests: Property<Boolean>) {
      project.tasks.withType(AbstractTestTask::class.java).configureEach {
         outputs.upToDateWhen { !alwaysRerunTests.getOrElse(false) }
      }
   }

   /**
    * Forwards the tests arg and test filters from the Gradle test tasks to Kotest in the form
    * of environment variables that Kotest picks up and applies via a descriptor filter.
    * This allows us to run specific tests using the regular Gradle task.
    */
   @OptIn(ExperimentalKotest::class)
   private fun decorateGradleTestTask(project: Project, extension: KotestGradleExtension, task: AbstractTestTask) {

      // this has to happen at configuration time as its a final property
      // Gradle's no-discovered-tests check false-positives on non-JVM targets, where Gradle's
      // result counters stay at zero even when the whole suite ran successfully (#6257); on the
      // JVM (Gradle's Test task) the check works correctly, so it is left enabled there
      if (task !is Test && task.hasProperty(FAIL_ON_NO_DISCOVERED_TESTS)) {
         task.setProperty(FAIL_ON_NO_DISCOVERED_TESTS, false)
      }

      task.doFirst {

         // when running Gradle from IntelliJ, the test tasks are forked and so the idea.active system property
         // isn't available when we're inside the engine, so we propagate an env variable to do the same thing
         // we need to run this from doFirst, because this needs to be detected when the task starts not when its configured
         if (System.getProperty(IDEA_ACTIVE_SYSPROP) != null) {
            setEnvVar(task, IDEA_ACTIVE_ENV, "true")
         }

         if (extension.showIgnoreReasons.getOrElse(false)) {
            setEnvVar(task, KOTEST_SHOW_IGNORE_REASONS, "true")
         }

         if (extension.truncateTestNamesInGradle.getOrElse(false)) {
            setEnvVar(task, KOTEST_TRUNCATE_TEST_NAMES, "true")
         }

         val includes = when (val f = task.filter) {
            is DefaultTestFilter -> f.includePatterns + f.commandLineIncludePatterns
            else -> f.includePatterns
         }

         logger.info("Include patterns set on test filter: $includes")

         if (includes.isNotEmpty()) {
            val pattern = includes.joinToString(";")
            setEnvVar(task, KOTEST_INCLUDE_PATTERN, pattern)
         }

         when (task) {
            is KotlinJsTest -> {
               // https://github.com/kotest/kotest/issues/5704
               // without resetting the filters, the KotlinJsTest task will also try filtering the tests,
               // but it is unaware of Kotest's generated tests, so we must remove the filter from its eyes
               // this does mean that you can't combine kotlin.test tests and Kotest tests and expect
               // to filter the kotlin.test ones
               logger.info("Cleaning test filter for task ${task.name} to avoid filtering Kotlin.test tests")
               task.filter.excludePatterns.clear()
               task.filter.includePatterns.clear()
               when (val filter = task.filter) {
                  is DefaultTestFilter -> filter.commandLineIncludePatterns.clear()
               }
               task.filter.isFailOnNoMatchingTests = false
            }
         }
      }
   }

   /**
    * Detects Gradle's JvmTestSuite plugin and, for each suite, sets the [JVM_TEST_SUITE]
    * environment variable on the suite's test task during execution so the Kotest runtime (and reporters
    * such as the Allure extension) can identify which suite is currently executing.
    */
   private fun handleJvmTestSuites(project: Project) {
      project.plugins.withId("jvm-test-suite") {
         val testing = project.extensions.getByType(TestingExtension::class.java)
         testing.suites.withType(JvmTestSuite::class.java).configureEach {
            // By Gradle convention, each JvmTestSuite creates a Test task with the same name as
            // the suite (e.g. suite "integrationTest" → task "integrationTest"). We use this
            // naming convention to look up the task rather than going through suite.targets, whose
            // return type (ExtensiblePolymorphicDomainObjectContainer<? extends JvmTestSuiteTarget>)
            // is only available in gradle-core-api and not in the public gradleApi() dependency.
            val suiteName = name
            project.tasks.withType(Test::class.java).matching { it.name == suiteName }.configureEach {
               val testTask = this
               doFirst {
                  setEnvVar(testTask, JVM_TEST_SUITE, testTask.name)
               }
            }
         }
      }
   }

   private fun setEnvVar(task: AbstractTestTask, name: String, value: String) {
      task.logger.info("Setting environment variable $name=$value for task ${task.name}")
      when (task) {
         is KotlinJsTest -> task.environment(name, value)
         is KotlinNativeTest -> task.environment(name, value, false)
         is Test -> task.environment(name, value)
      }
   }

   /**
    * Loads the version of this plugin from the kotest.gradle.properties file.
    * This version is used to set the version of the kotest framework symbol processor.
    */
   private fun version(): String {
      val props = Properties()
      props.load(this::class.java.getResourceAsStream("/kotest.gradle.properties"))
      return props.getProperty("version")
   }

   @Deprecated("Prefer the standard Gradle test task")
   private fun handleKotlinJvm(project: Project, extension: KotestGradleExtension) {
      project.plugins.withType<KotlinPluginWrapper> {
         val existing = project.tasks.findByName(TEST_TASK_NAME)
         when (existing) {
            null -> project.logger.info("> No test task found in project ${project.name} - no Kotest task will be added")
            // no need for a target name for standalone jvm
            is Test -> configureJvmTask(TEST_TASK_NAME, project, null, extension)
         }
      }
   }

   private fun configureJvmTask(
      sourceSetName: String,
      project: Project,
      target: String?,
      extension: KotestGradleExtension
   ) {
      // Gradle's best practice is to only apply to this project, and users add the plugin to each subproject
      // see https://docs.gradle.org/current/userguide/isolated_projects.html
      val jvmKotest = project.tasks.register(JVM_KOTEST_NAME, KotestJvmTask::class) {
         onlyIf { extension.customGradleTask.getOrElse(false) }

         group = JavaBasePlugin.VERIFICATION_GROUP
         description = TASK_DESCRIPTION

         val java = project.extensions.getByType(JavaPluginExtension::class.java)
         val sourceSet = java.sourceSets.findByName(sourceSetName)
            ?: throw StopExecutionException("Could not find source set '$sourceSetName'")

         // I don't know why this has to be set here and not inside the exec method
         // it works for JVM but not KMP JVM
         // I think the KMP version must be shadowing the mainClass variable somewhere
         mainClass.set(LAUNCHER_MAIN_CLASS)
         classpath = sourceSet.runtimeClasspath

         // we don't want to abort test runs when we have test failures for one target
         isIgnoreExitValue = true

         // we need this to scan for specs at runtime
         testSourceSetClasspath.set(sourceSet.runtimeClasspath)

         moduleName.set(project.name)
         moduleTestReportsDir.set(getModuleTestReportsDir(project, name))
         rootTestReportsDir.set(getRootTestReportsDir(project, name))
         targetName.set(target)

         // we can execute check or test tasks with -Pkotest.include and this will then be
         // passed to the kotest runtime as an environment variable to filter specs and tests
         project.providers.gradleProperty(KOTEST_INCLUDE_PROPERTY).orNull?.let { include.set(it) }

         // these are the JVM compile tasks that produce the classes we want to test
         inputs.files(project.tasks.withType<KotlinCompile>().map { it.outputs.files })
      }

      project.tasks.getByName(KOTEST_TASK_NAME) {
         project.logger.info("Configuring kotest task for $sourceSetName")
         dependsOn(jvmKotest)
      }
   }

   private fun handleMultiplatform(project: Project, extension: KotestGradleExtension) {
      project.plugins.withType<KotlinMultiplatformPluginWrapper> { // this is the multiplatform plugin, not the kotlin plugin
         project.extensions.configure<KotlinMultiplatformExtension> { // this is the multiplatform extension
            this.targets
               .configureEach {
                  val target = this
                  if (name !in unsupportedTargets) {
                     when (platformType) {
                        KotlinPlatformType.androidJvm -> handleMultiplatformAndroid(target, extension)
                        KotlinPlatformType.common -> Unit // these are not buildable targets, so we skip them
                        KotlinPlatformType.jvm -> if (extension.customGradleTask.getOrElse(false))
                           handleMultiplatformJvm(target, extension)

                        KotlinPlatformType.js -> handleJs(target, extension)
                        // some example values
                        // Testable target: linuxX64, platformType: native, disambiguationClassifier: linuxX64
                        // Testable target: mingwX64, platformType: native, disambiguationClassifier: mingwX64
                        KotlinPlatformType.wasm -> handleWasm(target, extension)
                        KotlinPlatformType.native -> handleNative(target, extension)
                     }
                  }
               }
         }
      }
   }

   private fun handleMultiplatformJvm(target: KotlinTarget, extension: KotestGradleExtension) {
      val existing = target.project.tasks.findByName(JVM_TEST_NAME)
      when (existing) {
         null -> target.project.logger.info("> No $JVM_TEST_NAME task found in project ${target.project.name} - no $JVM_KOTEST_NAME task will be added")
         is KotlinJvmTest -> configureJvmTask(JVM_TEST_NAME, target.project, "jvm", extension)
      }
   }

   private fun handleNative(target: KotlinTarget, kotestExtension: KotestGradleExtension) {
      val nativeTaskName = nativeTestTaskName(target)
      when (val existing = target.project.tasks.findByName(nativeTaskName)) {

         // sometimes a native target might not exist because either tests are not supported (eg android native)
         // or the target is not buildable on the current host (eg ios target on a linux host)
         null -> target.project.logger.info("> Skipping tests for ${target.name} because no task $nativeTaskName found")

         is KotlinNativeTest -> {
            // we don't want to wire stuff to non-enabled targets (i.e. ios target on a linux host),
            // so we check if the task is enabled
            if (!existing.isEnabled) return

            // the ksp plugin will create a configuration for each target that contains
            // the symbol processors used by the test configuration. We want to wire in
            // the kotest symbol processor to this configuration, so the user doesn't have to manually
            // do it for every different native target (there could be many!)
            wireKsp(target.project, kspConfigurationName(target))

            // wire in the kmp test task into our kotest task
            if (kotestExtension.customGradleTask.getOrElse(false))
               target.project.tasks.getByName(KOTEST_TASK_NAME) {
                  target.project.logger.info("> Configuring kotest task for $nativeTaskName")
                  dependsOn(existing)
               }
         }
      }
   }

   // wasmJs and wasmWasi land here, so we must not use hardcoded names
   private fun handleWasm(target: KotlinTarget, kotestExtension: KotestGradleExtension) {
      if (target is KotlinJsIrTarget) {
         when (target.wasmTargetType) {
            KotlinWasmTargetType.JS -> {
               // the ksp plugin will create a configuration named kspWasmJsTest that contains
               // the symbol processors used by the test configuration. We want to wire in
               // the kotest symbol processor to this configuration so the user doesn't have to manually
               target.project.logger.info("> Configuring kotest KSP processor for $KSP_WASM_JS_SOURCESET")
               wireKsp(target.project, KSP_WASM_JS_SOURCESET)
               if (kotestExtension.customGradleTask.getOrElse(false))
                  target.project.tasks.getByName(KOTEST_TASK_NAME) {
                     target.project.logger.info("> Configuring kotest task for $KSP_WASM_JS_SOURCESET")
                     dependsOn(target.project.tasks[WASM_JS_TEST_TASK_NAME])
                  }
            }

            KotlinWasmTargetType.WASI -> {
               target.subTargets.configureEach {
                  val subtarget = this
                  target.project.logger.info("> Configuring kotest KSP processor for ${subtarget.name}")
                  // the ksp plugin will create a configuration named kspWasmWasiTest that contains
                  // the symbol processors used by the test configuration. We want to wire in
                  // the kotest symbol processor to this configuration so the user doesn't have to manually
                  wireKsp(target.project, KSP_WASM_WASI_SOURCESET)
               }
            }

            else -> Unit
         }
      }
   }

   private fun handleJs(target: KotlinTarget, kotestExtension: KotestGradleExtension) {
      if (target is KotlinJsIrTarget) {
         // the ksp plugin will create a configuration named kspJsTest that contains
         // the symbol processors used by the test configuration. We want to wire in
         // the kotest symbol processor to this configuration so the user doesn't have to manually
         wireKsp(target.project, KSP_JS_SOURCESET)
         if (kotestExtension.customGradleTask.getOrElse(false))
            target.project.tasks.getByName(KOTEST_TASK_NAME) {
               target.project.logger.info("> Configuring kotest task for $JS_TEST_TASK_NAME")
               dependsOn(target.project.tasks[JS_TEST_TASK_NAME])
            }
      }
   }

   private fun handleMultiplatformAndroid(target: KotlinTarget, kotestExtension: KotestGradleExtension) {
      when (target) {
         is KotlinAndroidTarget -> configureAndroid(target.project, target.compilations, "android", kotestExtension)

         // the com.android.kotlin.multiplatform.library plugin, required for Android in KMP projects
         // from AGP 9, registers an androidJvm target that is not a KotlinAndroidTarget (#6132);
         // its unit tests live in the hostTest compilation, run by the androidHostTest task
         else -> configureAndroidHostTest(target, kotestExtension)
      }
   }

   /**
    * Wires a kotest task into the [HOST_TEST_COMPILATION] compilation of an android target created
    * by the `com.android.kotlin.multiplatform.library` plugin, which hosts the unit tests of that
    * target. Device tests (instrumentation) are not supported by Kotest.
    */
   private fun configureAndroidHostTest(target: KotlinTarget, kotestExtension: KotestGradleExtension) {
      val project = target.project
      val compilation = target.compilations.findByName(HOST_TEST_COMPILATION)
      if (compilation == null) {
         // host tests are disabled by default in the android multiplatform library plugin
         project.logger.info("> Skipping tests for ${target.name} because no $HOST_TEST_COMPILATION compilation found")
         return
      }

      if (kotestExtension.customGradleTask.getOrElse(false)) {
         val runtimeConfigurationName = compilation.runtimeDependencyConfigurationName
            ?: error("No runtime dependency configuration found for compilation ${compilation.name}")

         val runtimeConfiguration = project.configurations.findByName(runtimeConfigurationName)
            ?: error("No configuration found for $runtimeConfigurationName")

         // to run specs we need to include dependencies and the compiled output
         val runtimeWithTests = project.objects.fileCollection()
            .from(runtimeConfiguration)
            .from(compilation.output.allOutputs)

         val kotestTaskName = KOTEST_ANDROID_HOST_TEST_NAME

         val task = project.tasks.register(kotestTaskName, KotestAndroidTask::class) {

            group = JavaBasePlugin.VERIFICATION_GROUP
            description = TASK_DESCRIPTION

            // I don't know why this has to be set here and not inside the exec method
            // it works for JVM but not KMP JVM
            // I think the KMP version must be shadowing the mainClass variable somewhere
            mainClass.set(LAUNCHER_MAIN_CLASS)
            classpath = runtimeWithTests

            // we don't want to abort test runs when we have test failures for one target
            isIgnoreExitValue = true

            // for specs we only care about what's outputted by this compilation
            specsClasspath.set(compilation.output.allOutputs)

            // we set the test reports dir to the standard android test reports dir
            // this will result in something like build/test-results/kotestAndroidHostTest
            moduleTestReportsDir.set(getModuleTestReportsDir(project, name))
            rootTestReportsDir.set(getRootTestReportsDir(project, name))
            compilationName.set(compilation.name)
            targetName.set(target.name)

            // we can execute check or test tasks with -Pkotest.include and this will then be
            // passed to the kotest runtime as an environment variable to filter specs and tests
            project.providers.gradleProperty(KOTEST_INCLUDE_PROPERTY).orNull?.let { include.set(it) }

            // we depend on the standard android host test task to ensure compilation has happened
            dependsOn(ANDROID_HOST_TEST_TASK_NAME)
            inputs.files(project.tasks.named(ANDROID_HOST_TEST_TASK_NAME).map { it.outputs.files })
         }

         // this means that this kotest task will be run when the user runs "gradle kotest"
         project.tasks.getByName(KOTEST_TASK_NAME) {
            project.logger.info("> Configuring kotest task for $kotestTaskName")
            dependsOn(task)
         }
      }
   }

   private fun handleAndroid(project: Project, kotestExtension: KotestGradleExtension) {
      project.plugins.withType<KotlinAndroidPluginWrapper> {
         project.extensions.configure<KotlinAndroidExtension> {
            configureAndroid(project, target.compilations, null, kotestExtension)
         }
      }
   }

   private fun configureAndroid(
      project: Project,
      compilations: NamedDomainObjectContainer<out KotlinCompilation<out Any>>,
      target: String?,
      kotestExtension: KotestGradleExtension,
   ) {
      // example compilations for a typical project:
      // [debug, debugAndroidTest, debugUnitTest, release, releaseUnitTest]

      // unitTest compilations are the ones that run on the JVM, not on an android device.

      // The androidTest compilations are the ones that run on an android device or simulator, also known as instrumentation tests.
      // debug and release are called build types in android speak

      // Kotest only supports unit tests, not instrumentation tests, so we can filter to
      // compilations that ends with UnitTest. In a standard android project these would be debugUnitTest
      // and releaseUnitTest, but if someone has custom build types then there could be more.
      compilations.matching { it.name.endsWith(ANDROID_UNIT_TEST_SUFFIX) }.configureEach {
         val compilation = this

         val runtimeDependencyConfigurationName = compilation.runtimeDependencyConfigurationName
            ?: error("No runtime dependency configuration found for compilation ${compilation.name}")

         val rt: Configuration = project.configurations.findByName(runtimeDependencyConfigurationName)
            ?: error("No configuration found for $runtimeDependencyConfigurationName")

         // filters the runtime files to only jars
         val runtimeFiles = rt.incoming.artifactView {
            attributes {
               attribute(ARTIFACT_TYPE, TYPE_CLASSES_JAR)
            }
         }.files

         // to run specs we need to include dependencies and the compiled output
         val runtimeWithTests = project.objects.fileCollection()
            .from(runtimeFiles)
            .from(compilation.output.allOutputs) // this is the compiled output from this compilation

         // gradle best practice is to only apply to this project, and users add the plugin to each subproject
         // see https://docs.gradle.org/current/userguide/isolated_projects.html
         val kotestTaskName = androidKotestTaskName(compilation)

         if (kotestExtension.customGradleTask.getOrElse(false)) {
            val task = project.tasks.register(kotestTaskName, KotestAndroidTask::class) {

               group = JavaBasePlugin.VERIFICATION_GROUP
               description = TASK_DESCRIPTION

               // I don't know why this has to be set here and not inside the exec method
               // it works for JVM but not KMP JVM
               // I think the KMP version must be shadowing the mainClass variable somewhere
               mainClass.set(LAUNCHER_MAIN_CLASS)
               classpath = runtimeWithTests

               // we don't want to abort test runs when we have test failures for one target
               isIgnoreExitValue = true

               // for specs we only care about what's outputted by this compilation
               specsClasspath.set(compilation.output.allOutputs)

               // we set the test reports dir to the standard android test reports dir
               // this will result in something like build/test-results/kotestDebugUnitTest
               moduleTestReportsDir.set(getModuleTestReportsDir(project, name))
               rootTestReportsDir.set(getRootTestReportsDir(project, name))
               compilationName.set(compilation.name)

               if (target != null)
                  targetName.set(target + " " + androidBuildType(compilation))

               // we can execute check or test tasks with -Pkotest.include and this will then be
               // passed to the kotest runtime as an environment variable to filter specs and tests
               project.providers.gradleProperty(KOTEST_INCLUDE_PROPERTY).orNull?.let { include.set(it) }

               // we depend on the standard android test task to ensure compilation has happened
               dependsOn(androidTestTaskName(compilation))
               inputs.files(project.tasks.named(androidTestTaskName(compilation)).map { it.outputs.files })
            }

            // this means this kotest task will be run when the user runs "gradle kotest"
            project.tasks.getByName(KOTEST_TASK_NAME) {
               project.logger.info("> Configuring kotest task for $kotestTaskName")
               dependsOn(task)
            }
         }
      }
   }

   /**
    * Returns "release" or "debug" depending on the current build type, etc.
    */
   private fun androidBuildType(compilation: KotlinCompilation<*>): String {
      require(compilation.name.endsWith(ANDROID_UNIT_TEST_SUFFIX)) { "Only unit tests are supported" }
      return compilation.name.removeSuffix(ANDROID_UNIT_TEST_SUFFIX).lowercase()
   }

   /**
    * Returns the standard Android test task for a compilation.
    * For a compilation named "debugUnitTest", this will return "testDebugUnitTest".
    */
   private fun androidTestTaskName(compilation: KotlinCompilation<*>): String {
      // this will result in something like testDebugUnitTest
      return "test" + compilation.name.replaceFirstChar { it.uppercase() }
   }

   /**
    * Returns a name for a Kotest task aimed at an Android compilation.
    * For a compilation named "debugUnitTest", this will return "kotestDebugUnitTest", which
    * is an analogous name to the standard Android test task "testDebugUnitTest".
    */
   private fun androidKotestTaskName(compilation: KotlinCompilation<*>): String {
      val capitalTarget = compilation.name.replaceFirstChar { it.uppercase() }
      return "kotest$capitalTarget"
   }

   /**
    * Returns the name of the KSP task for a test compilation.
    * The KSP plugin uses the format ksp<TargetName>Test eg kspLinuxX64Test or kspWasmJsTest.
    */
   private fun kspConfigurationName(target: KotlinTarget): String {
      return "ksp${target.name.replaceFirstChar { it.uppercase() }}Test"
   }

   private fun nativeTestTaskName(target: KotlinTarget): String {
      return target.name + "Test"
   }

   /**
    * 1. Checks for the presence of com.google.devtools.ksp and stops execution if missing
    * 2. Wires the Kotest symbol procesor for the target
    */
   internal fun wireKsp(project: Project, configurationName: String) {
      if (!project.pluginManager.hasPlugin(KSP_PLUGIN_ID)) {
         throw StopExecutionException(
            "KSP neither found in root project nor ${project.name}, " +
               "please add 'com.google.devtools.ksp' to the project's plugins. See Kotest docs here: https://kotest.io/docs/framework/project-setup.html"
         )
      }

      // handles the case when the configuration is already created
      project.configurations.configureEach {
         if (name == configurationName) {
            project.dependencies.add(configurationName, "io.kotest:kotest-framework-symbol-processor:${kotestVersion}")
         }
      }

      // handles the case when the configuration is created after this plugin is applied
      project.configurations.whenObjectAdded {
         if (name == configurationName) {
            // use the same version as this plugin
            project.dependencies.add(configurationName, "io.kotest:kotest-framework-symbol-processor:${kotestVersion}")
         }
      }
   }

   private fun getModuleTestReportsDir(project: Project, taskName: String): Provider<Directory> {
      val baseDirectory = project.layout.buildDirectory
      return baseDirectory.dir("$TESTS_DIR_NAME/$taskName")
   }

   private fun getRootTestReportsDir(project: Project, taskName: String): Provider<Directory> {
      // reading the layout of the root project is not allowed with Gradle isolated projects,
      // so the default build directory of the root project is used instead
      val rootBuildDirectory = project.rootDir.resolve(Project.DEFAULT_BUILD_DIR_NAME)
      val baseDirectory = project.objects.directoryProperty().fileValue(rootBuildDirectory)
      return baseDirectory.dir("$TESTS_DIR_NAME/$taskName")
   }
}
