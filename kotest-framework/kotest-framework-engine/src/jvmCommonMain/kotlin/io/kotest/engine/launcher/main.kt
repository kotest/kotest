package io.kotest.engine.launcher

import io.kotest.core.descriptors.DescriptorPaths
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecRef
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.cli.parseArgs
import io.kotest.engine.extensions.filter.IncludeDescriptorFilter
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.listener.LoggingTestEngineListener
import io.kotest.engine.listener.TestEngineListener
import io.kotest.engine.reports.JunitXmlReportTestEngineListener
import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.reflect.KClass
import kotlin.system.exitProcess

object LauncherArgs {

   // required to pass the specs to the engine
   const val ARG_SPECS = "specs"

   // these are optional

   // used to specify if we want team city or console output
   const val ARG_LISTENER = "listener"

   // used to filter to a single spec or test within a spec
   const val ARG_INCLUDE = "include"

   // used to add a target name to the test reporters
   const val ARG_TARGET_NAME = "target-name"

   // sets the location of the test-reports directory in the build directory
   const val ARG_ROOT_TEST_REPORTS_DIR = "root-test-reports-dir"
   const val ARG_MODULE_TEST_REPORTS_DIR = "module-test-reports-dir"

   // these are deprecated kotest 5 flags kept for backwards compatibility
   @Deprecated("Kotest 5 backwards compatibility, not used by kotest 6")
   const val ARG_SPEC = "spec"

   @Deprecated("Kotest 5 backwards compatibility, not used by kotest 6")
   const val TESTPATH = "testpath"

   @Deprecated("Kotest 5 backwards compatibility, not used by kotest 6")
   const val REPORTER = "reporter"

   @Deprecated("Kotest 5 backwards compatibility, not used by kotest 6")
   const val WRITER = "writer"
}

/**
 * The entry point for the launcher.
 *
 * Parses the cli args, creates [io.kotest.engine.listener.TestEngineListener]s and invokes
 * the test engine using a [TestEngineLauncher].
 *
 * --- IMPORTANT NOTE ---
 * This is used by the Gradle and Intellij plugins (and other third party clients).
 * Therefore, the package name and contract for this main method **MUST** remain backwards compatible.
 */
@Suppress("DEPRECATION")
fun main(args: Array<String>) {

   val launcherArgs = parseArgs(args.toList())
//   println("Launcher args: $launcherArgs")

   // The engine *must* be given the classes to execute - in Kotest 6 the engine does not perform scanning
   // It is the responsibility of the caller to pass this information.
   // In Kotest 5 a similar argument was called --spec to specify a single class but kotest 6 uses --specs
   // we need to support both so people can run kotest5 and kotest6 projects with the same plugin
   // since Kotest 6.2 we support a special --specs scan arg which will use classpath scanning to find specs
   val specsArg = launcherArgs[LauncherArgs.ARG_SPECS]
      ?: launcherArgs[LauncherArgs.ARG_SPEC]
      ?: error("The ${LauncherArgs.ARG_SPECS} arg must be provided")

   val classes = specClasses(specsArg)

   // we support --include to support an exact descriptor path as a way to run a single test
   val descriptorFilter = buildIncludeFilter(launcherArgs)

   // Kotest 5 supported --testpath and didn't support the descriptor selector, only the test name
   // but we can combine that with the --spec arg which we know must be present in kotest 5 if testpath is
   // we need to support both so people can run kotest5 and kotest6 projects with the same plugin
   val descriptorFilterKotest5 = buildKotest5DescriptorFilter(launcherArgs)

   // this is the output listener that will write to the console or teamcity so we can see tests running
   val consoleListener = buildOutputTestEngineListener(launcherArgs)

   // this is used so we can see if any test failed and so exit with a non-zero code
   val collector = CollectingTestEngineListener()

   val result = kotlinx.coroutines.runBlocking {
      TestEngineLauncher()
         .withListener(collector)
         .withListener(LoggingTestEngineListener) // we use this to write to the kotest log file if enabled
         .withListener(consoleListener)
         .withListener(buildJunitXmlTestEngineListener(LauncherArgs.ARG_ROOT_TEST_REPORTS_DIR, launcherArgs))
         .withListener(buildJunitXmlTestEngineListener(LauncherArgs.ARG_MODULE_TEST_REPORTS_DIR, launcherArgs))
         .withSpecRefs(classes.map { SpecRef.Reference(it, it.java.name) })
         .addExtensions(listOfNotNull(descriptorFilter, descriptorFilterKotest5))
         .execute()
   }

   if (result.errors.isNotEmpty())
      println("Test suite had errors")

   // there could be threads in the background that will stop the launcher shutting down
   // for example if a test keeps a thread running,
   // so we must force the exit
   if (collector.errors) exitProcess(1) else exitProcess(0)
}

@Suppress("DEPRECATION")
private fun buildOutputTestEngineListener(launcherArgs: Map<String, String>): TestEngineListener {
   return TestEngineListenerBuilder.builder()
      .withType(
         launcherArgs[LauncherArgs.ARG_LISTENER] ?: launcherArgs[LauncherArgs.REPORTER]
         ?: launcherArgs[LauncherArgs.WRITER]
      )
      .build()
}

private fun buildJunitXmlTestEngineListener(argName: String, launcherArgs: Map<String, String>): TestEngineListener? {
   return launcherArgs[argName]?.let { xmldir ->
      val hostname = try {
         InetAddress.getLocalHost().hostName
      } catch (_: UnknownHostException) {
         InetAddress.getLoopbackAddress().hostAddress
      }
      JunitXmlReportTestEngineListener(xmldir, hostname, launcherArgs[LauncherArgs.ARG_TARGET_NAME])
   }
}

private fun buildIncludeFilter(launcherArgs: Map<String, String>): IncludeDescriptorFilter? {
   return launcherArgs[LauncherArgs.ARG_INCLUDE]?.let { include ->
      IncludeDescriptorFilter(DescriptorPaths.parse(include))
   }
}

@Suppress("DEPRECATION")
@Deprecated("Kotest 5 backwards compatibility, not used by kotest 6")
private fun buildKotest5DescriptorFilter(launcherArgs: Map<String, String>): IncludeDescriptorFilter? {
   return launcherArgs[LauncherArgs.TESTPATH]?.let { test ->
      launcherArgs[LauncherArgs.ARG_SPEC]?.let { spec ->
         IncludeDescriptorFilter(DescriptorPaths.parse("$spec/$test"))
      }
   }
}

/**
 * Loads the spec classes named by the --specs arg, or found by classpath scanning when it is `scan`.
 *
 * The classes are loaded without being initialized, so that a spec the engine skips, for example
 * one annotated with `@DoNotDiscover` or `@Ignored`, is never instantiated. For an `object` spec,
 * initializing the class would create the instance and run its initializer.
 */
@Suppress("UNCHECKED_CAST")
internal fun specClasses(specsArg: String): List<KClass<out Spec>> = when (specsArg) {
   "scan" -> SpecScanner.scan()
   else -> specsArg.split(';').map { loadClass(it).kotlin as KClass<out Spec> }
}

/**
 * Loads the class [name] without initializing it.
 */
internal fun loadClass(name: String): Class<*> = Class.forName(name, false, LauncherArgs::class.java.classLoader)
