package io.kotest.engine.config

import io.kotest.common.ExperimentalKotest
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.Extension
import io.kotest.core.names.DuplicateTestNameMode
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.Spec
import io.kotest.core.spec.functionOverrideCallbacks
import io.kotest.core.test.TestCaseOrder
import io.kotest.engine.concurrency.TestExecutionMode
import io.kotest.engine.coroutines.CoroutineDispatcherFactory
import io.kotest.engine.extensions.EmptyExtensionRegistry
import io.kotest.engine.extensions.ExtensionRegistry
import io.kotest.engine.spec.RandomTestCaseOrder

/**
 * The [SpecConfigResolver] is responsible for returning the runtime value to use for a given
 * configuration setting based on the various sources of configuration.
 *
 * This class handles settings that should only be configured at the spec level,
 * such as test execution order, or test ordering.
 *
 * For project level settings, see [ProjectConfigResolver].
 * For test level settings, see [TestConfigResolver].
 *
 *  Order of precedence for each setting from highest priority to lowest:
 *
 * - spec level individual test settings
 * - spec level defaults from setting [io.kotest.core.spec.Spec.defaultTestConfig]
 * - package level defaults from [io.kotest.core.config.AbstractPackageConfig]
 * - project level defaults from [io.kotest.core.config.AbstractProjectConfig]
 * - system property overrides
 * - kotest defaults
 */
@OptIn(ExperimentalKotest::class)
class SpecConfigResolver internal constructor(
   private val projectConfig: AbstractProjectConfig?,
   private val registry: ExtensionRegistry,
   internal val randomTestCaseOrder: RandomTestCaseOrder,
) {

   constructor(
      projectConfig: AbstractProjectConfig?,
      registry: ExtensionRegistry,
   ) : this(projectConfig, registry, RandomTestCaseOrder())

   constructor() : this(null)
   constructor(config: AbstractProjectConfig?) : this(config, EmptyExtensionRegistry)

   private val systemPropertyConfiguration = loadSystemPropertyConfiguration()

   /**
    * Resolves the [TestExecutionMode] for the given spec, first checking spec level config,
    * before using project level default.
    */
   fun testExecutionMode(spec: Spec): TestExecutionMode {
      return spec.testExecutionMode
         ?: spec.testExecutionMode()
         ?: loadPackageConfigs(spec).firstNotNullOfOrNull { it.testExecutionMode }
         ?: projectConfig?.testExecutionMode
         ?: Defaults.TEST_EXECUTION_MODE
   }

   /**
    * Resolves the [IsolationMode] for the given spec.
    */
   fun isolationMode(spec: Spec): IsolationMode {
      return spec.isolationMode()
         ?: spec.isolationMode
         ?: loadPackageConfigs(spec).firstNotNullOfOrNull { it.isolationMode }
         ?: projectConfig?.isolationMode
         ?: systemPropertyConfiguration?.isolationMode()
         ?: Defaults.ISOLATION_MODE
   }

   /**
    * Returns the [TestCaseOrder] applicable for the root tests in this spec.
    */
   fun testCaseOrder(spec: Spec): TestCaseOrder {
      @Suppress("DEPRECATION")
      return spec.testOrder
         ?: spec.testCaseOrder
         ?: spec.testCaseOrder()
         ?: spec.defaultTestConfig?.testOrder
         ?: loadPackageConfigs(spec).firstNotNullOfOrNull { it.testCaseOrder }
         ?: projectConfig?.testCaseOrder
         ?: Defaults.TEST_CASE_ORDER
   }

   /**
    * Returns the seed used to shuffle root tests when the [TestCaseOrder] is [TestCaseOrder.Random].
    *
    * This is the project's `randomOrderSeed` if set (in project config, or by system property or
    * environment variable), otherwise a seed chosen once for this engine run.
    */
   internal fun randomTestCaseOrderSeed(): Long {
      return randomTestCaseOrder.seed(
         projectConfig?.randomOrderSeed ?: systemPropertyConfiguration?.randomOrderSeed()
      )
   }

   /**
    * Returns the [DuplicateTestNameMode] applicable for the tests in this spec.
    */
   fun duplicateTestNameMode(spec: Spec): DuplicateTestNameMode {
      return spec.duplicateTestNameMode
         ?: spec.duplicateTestNameMode()
         ?: spec.defaultTestConfig?.duplicateTestNameMode
         ?: loadPackageConfigs(spec).firstNotNullOfOrNull { it.duplicateTestNameMode }
         ?: projectConfig?.duplicateTestNameMode
         ?: systemPropertyConfiguration?.duplicateTestNameMode()
         ?: Defaults.DUPLICATE_TEST_NAME_MODE
   }

   fun coroutineDispatcherFactory(spec: Spec): CoroutineDispatcherFactory? {
      return spec.coroutineDispatcherFactory
         ?: spec.coroutineDispatcherFactory()
         ?: projectConfig?.coroutineDispatcherFactory
   }

   /**
    * Returns all [Extension]s applicable to a [Spec]. This includes extensions via
    * function overrides, those registered explicitly in the spec as part of the DSL,
    * package level extensions from [io.kotest.core.config.AbstractPackageConfig]s,
    * and project wide extensions from configuration.
    */
   fun extensions(spec: Spec): List<Extension> {
      return spec.extensions + // overriding the extensions val in the spec
         spec.functionOverrideCallbacks() + // dsl
         spec.extensions() + // added to the spec via the `extension` functions which is also called by mountable extensions
         loadPackageConfigs(spec).flatMap { it.extensions } + // package level extensions
         (projectConfig?.extensions ?: emptyList()) + // extensions defined at the project level
         registry.all() // globals
   }
}
