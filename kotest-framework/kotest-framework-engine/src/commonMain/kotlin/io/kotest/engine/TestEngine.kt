package io.kotest.engine

import io.kotest.common.JVMOnly
import io.kotest.common.KotestInternal
import io.kotest.core.Logger
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.ProjectExtension
import io.kotest.core.project.FilterAbstractSpecsTransformer
import io.kotest.core.project.ProjectContext
import io.kotest.core.project.SortSpecsTransformer
import io.kotest.core.project.TestSuite
import io.kotest.engine.config.ProjectConfigDumper
import io.kotest.engine.config.ProjectConfigResolver
import io.kotest.engine.extensions.ExtensionRegistry
import io.kotest.engine.extensions.ProjectExtensions
import io.kotest.engine.listener.TestEngineInitializedContext
import io.kotest.engine.listener.TestEngineListener
import io.kotest.engine.tags.TagExpression
import io.kotest.engine.test.output.excludeFromOutputCapture
import io.kotest.engine.test.output.withOutputCapture
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

@KotestInternal
data class TestEngineConfig(
   val listener: TestEngineListener,
   val projectConfig: AbstractProjectConfig?,
   val explicitTags: TagExpression?,
   val registry: ExtensionRegistry,
)

/**
 * Multiplatform Kotest Test Engine.
 *
 * The scheduling of tests is delegated to a [TestSuiteScheduler] which is responsible for the concurrent dispatch
 * of each spec in a [TestSuite].
 */
@KotestInternal
class TestEngine(private val config: TestEngineConfig) {

   private val logger = Logger(this::class)

   /**
    * Starts execution of the given [TestSuite].
    */
   internal suspend fun execute(suite: TestSuite): EngineResult {
      logger.log { "Initiating test engine with ${suite.specs.size} specs" }

      // must be early so extensions and config resolvers have access to the props
      loadSystemProperties()

      val tags = TagExpression.Empty // todo = config.configuration.runtimeTagExpression()
      logger.log { "Tag expression: ${tags.expression}" }

      val context = TestEngineContext.create(
         suite = suite,
         tags = tags,
         registry = config.registry,
         projectConfig = resolveProjectConfig(config.projectConfig, suite.specs.map { it.fqn }.toSet()),
         // any spec or test may enable output capture, and listener output must never be captured
         listener = excludeFromOutputCapture(config.listener),
      )

      ProjectConfigDumper.dumpConfigIfEnabled(context)

      val result = invokeTestEngineListeners(context)

      writeFailuresIfEnabled(context)
      return TestDslChecker.checkForDslState(EmptyTestSuiteChecker.checkForEmptyTestSuite(context, result))
   }

   internal suspend fun invokeTestEngineListeners(context: TestEngineContext): EngineResult {

      context.listener.engineStarted()

      val result = withOutputCapture {
         executeWithProjectTimeout(context)
      }
      reportRandomTestCaseOrderSeed(context)
      result.errors.forEach {
         logger.log { "Error during test engine run: $it" }
         it.printStackTrace()
      }

      context.listener.engineFinished(result.errors)
      return result
   }

   /**
    * If the specs were shuffled by [io.kotest.core.spec.SpecExecutionOrder.Random], or any spec's root tests by
    * [io.kotest.core.test.TestCaseOrder.Random], prints the seed used, so a run that failed because of its order
    * can be repeated. Both are shuffled from the same seed.
    *
    * Printed before the engine finishes, so that runners still attribute the output to this run.
    */
   private fun reportRandomTestCaseOrderSeed(context: TestEngineContext) {
      val specOrderSeed = context.randomTestCaseOrder.specOrderSeed
      val testOrderSeed = context.randomTestCaseOrder.usedSeed
      val seed = specOrderSeed ?: testOrderSeed ?: return
      println(randomOrderSeedMessage(seed, specsShuffled = specOrderSeed != null, testsShuffled = testOrderSeed != null))
   }

   internal suspend fun executeWithProjectTimeout(context: TestEngineContext): EngineResult {
      return when (val timeout = context.projectConfigResolver.projectTimeout()) {
         null -> executeProjectExtensions(context, context.projectConfigResolver)
         else -> try {
            withTimeout(timeout) {
               executeProjectExtensions(context, context.projectConfigResolver)
            }
         } catch (_: TimeoutCancellationException) {
            val e = ProjectTimeoutException(timeout)
            EngineResult(listOf(e))
         } catch (t: Throwable) {
            EngineResult(listOf(t))
         }
      }
   }

   internal suspend fun executeProjectExtensions(
      context: TestEngineContext,
      projectConfigResolver: ProjectConfigResolver
   ): EngineResult {
      var result = EngineResult()
      var projectContext: ProjectContext = context.toProjectContext()
      val initial: suspend (ProjectContext) -> Unit =
         { result = executeProjectListeners(projectContext.toEngineContext(context), projectConfigResolver) }
      val chain: suspend (ProjectContext) -> Unit = projectConfigResolver.extensions()
         .filterIsInstance<ProjectExtension>()
         .foldRight(initial) { extension, acc: suspend (ProjectContext) -> Unit ->
            {
               extension.interceptProject(projectContext) {
                  projectContext = it
                  acc(projectContext)
               }
            }
         }
      return try {
         chain.invoke(context.toProjectContext())
         result
      } catch (t: Throwable) {
         result.addError(t)
      }
   }

   internal suspend fun executeProjectListeners(
      context: TestEngineContext,
      projectConfigResolver: ProjectConfigResolver,
   ): EngineResult {
      val result = executeProjectListenersAndSuite(context, projectConfigResolver)
      val closeError = runCatching { context.projectConfig?.coroutineDispatcherFactory?.close() }.exceptionOrNull()
      return result.addErrors(listOfNotNull(closeError))
   }

   private suspend fun executeProjectListenersAndSuite(
      context: TestEngineContext,
      projectConfigResolver: ProjectConfigResolver,
   ): EngineResult {

      // invalid configuration fails the run up front, rather than in the middle of a test
      val configErrors = listOfNotNull(runCatching { projectConfigResolver.outputCaptureMaxBytes() }.exceptionOrNull())
      if (configErrors.isNotEmpty()) return EngineResult(configErrors)

      val extensions = ProjectExtensions(projectConfigResolver)
      val beforeErrors = extensions.beforeProject()

      // if we have errors in the before project listeners, we'll not execute tests,
      // but instead immediately return those errors.
      if (beforeErrors.isNotEmpty()) return EngineResult(beforeErrors)

      val result = executeSuite(context)
      logger.log { "All specs completed. Errors: ${result.errors}" }

      val afterErrors = extensions.afterProject()

      // if we have errors in the after project listeners, we'll add those to any other errors during
      // the test suite execution.
      return result.addErrors(afterErrors)
   }

   internal suspend fun executeSuite(context: TestEngineContext): EngineResult {
      val suite = listOf(
         FilterAbstractSpecsTransformer,
         SortSpecsTransformer(context.projectConfigResolver, context.randomTestCaseOrder)
      ).fold(context.suite) { suite, transformer -> transformer.transform(suite) }
      return execute(context.copy(suite = suite))
   }

   internal suspend fun execute(context: TestEngineContext): EngineResult {
      return try {
         // lets the test engine listeners know that we're all setup and ready to begin the test suite
         context.listener.engineInitialized(
            TestEngineInitializedContext(
               suite = context.suite,
               tags = context.tags,
               registry = context.registry,
               projectConfig = context.projectConfig
            )
         )
         TestSuiteScheduler(context).schedule(context.suite)
         EngineResult()
      } catch (t: Throwable) {
         EngineResult(listOf(t))
      }
   }
}

/**
 * Loads ProjectConfig from the class and overrides the default, or returns
 * the given config if no other project is located.
 */
@JVMOnly
internal expect fun resolveProjectConfig(
   projectConfig: AbstractProjectConfig?,
   specFqns: Set<String>,
): AbstractProjectConfig?

@JVMOnly
internal expect fun writeFailuresIfEnabled(context: TestEngineContext)

/**
 * Loads system properties from a well-known props file from the classpath.
 */
@JVMOnly
internal expect fun loadSystemProperties()

internal fun randomOrderSeedMessage(seed: Long, specsShuffled: Boolean, testsShuffled: Boolean): String {
   val shuffled = when {
      specsShuffled && testsShuffled ->
         "specs ordered by SpecExecutionOrder.Random, and root tests of specs using TestCaseOrder.Random,"
      specsShuffled -> "specs ordered by SpecExecutionOrder.Random"
      else -> "root tests of specs using TestCaseOrder.Random"
   }
   return "Kotest: $shuffled were shuffled using seed $seed. " +
      "To repeat this order, set randomOrderSeed = $seed in project config, " +
      "or the kotest.framework.random.order.seed system property or environment variable."
}
