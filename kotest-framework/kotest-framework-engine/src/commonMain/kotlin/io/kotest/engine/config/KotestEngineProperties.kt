package io.kotest.engine.config

import io.kotest.core.spec.SpecExecutionOrder
import io.kotest.engine.config.KotestEngineProperties.TAG_EXPRESSION

object KotestEngineProperties {

   internal const val DUMP_CONFIG = "kotest.framework.dump.config"

   /**
    * Sets the tag expression that determines included/excluded tags.
    */
   internal const val TAG_EXPRESSION = "kotest.tags"

   /**
    * A comma separated list of tags to exclude.
    * For a more powerful way of including and excluding tags see [TAG_EXPRESSION].
    */
   internal const val EXCLUDE_TAGS = "kotest.tags.exclude"

   /**
    * A comma separated list of tags to include.
    * For a more powerful way of including and excluding tags see [TAG_EXPRESSION].
    */
   internal const val INCLUDE_TAGS = "kotest.tags.include"

   /**
    * A regex expression that is used to match the test [io.kotest.core.descriptors.Descriptor]'s path
    * to determine if a test should be included in the test plan or not.
    */
   internal const val FILTER_TESTS = "kotest.filter.tests"

   /**
    * A regex expression that is used to match the [io.kotest.common.reflection.bestName] of a class
    * to determine if a spec should be included in the test plan or not.
    */
   internal const val FILTER_SPECS = "kotest.filter.specs"

   /**
    * Specifies the name of a system property that is used to define a properties file to load, and
    * each property in that file is then in turn applied as a system property.
    */
   internal const val PROPERTIES_FILENAME = "kotest.properties.filename"

   /**
    * If set to true, then source ref's will not be created for test cases.
    * This may speed up builds (as the engine will not need to create stack traces to
    * generate line numbers) but will also reduce functionality in the intellij plugin
    * (by limiting the ability to drill directly into the test inside a file).
    */
   internal const val DISABLE_SOURCE_REF = "kotest.framework.sourceref.disable"

   /**
    * If set to true, disables the use of '!' as a prefix to disable tests.
    */
   internal const val DISABLE_BANG_PREFIX = "kotest.bang.disable"

   /**
    * The default [io.kotest.core.spec.IsolationMode] for specs.
    */
   internal const val ISOLATION_MODE = "kotest.framework.isolation.mode"

   /**
    * The default [io.kotest.core.test.AssertionMode] for tests.
    */
   internal const val ASSERTION_MODE = "kotest.framework.assertion.mode"

   /**
    * The default timeout for test cases.
    */
   const val TIMEOUT = "kotest.framework.timeout"

   /**
    * The default timeout for the entire test suite.
    */
   internal const val PROJECT_TIMEOUT = "kotest.framework.projecttimeout"

   internal const val LOG_LEVEL = "kotest.framework.loglevel"

   /**
    * The default timeout for each invocation of a test case.
    */
   const val INVOCATION_TIMEOUT = "kotest.framework.invocation.timeout"

   internal const val DISPLAY_FULL_TEST_PATH = "kotest.framework.testname.display.full.path"

   /**
    * Specify a fully qualified name to use for project config.
    * This class will be instantiated via reflection.
    */
   const val PROJECT_CONFIGURATION_FQN = "kotest.framework.config.fqn"

   /**
    *  If set -> filter testCases by this severity level and higher, else running all
    */
   internal const val TEST_SEVERITY = "kotest.framework.test.severity"

   /**
    * Enable assert softly globally.
    * */
   internal const val GLOBAL_ASSERT_SOFTLY = "kotest.framework.assertion.globalassertsoftly"

   internal const val COROUTINE_DEBUG_PROBES = "kotest.framework.coroutine.debug.probes"

   /**
    * Sets [io.kotest.core.config.AbstractProjectConfig.outputCapture]: one of `Never`, `OnFailure` or `Always`.
    */
   internal const val OUTPUT_CAPTURE = "kotest.framework.output.capture"

   /**
    * Sets [io.kotest.core.config.AbstractProjectConfig.outputCaptureMaxBytes].
    */
   internal const val OUTPUT_CAPTURE_MAX_BYTES = "kotest.framework.output.capture.max.bytes"

   /**
    * Sets [io.kotest.core.config.AbstractProjectConfig.outputCaptureSpecThreads].
    */
   internal const val OUTPUT_CAPTURE_SPEC_THREADS = "kotest.framework.output.capture.spec.threads"

   /**
    * Appends all tags associated with a test case to its display name.
    * */
   internal const val TEST_NAME_APPEND_TAGS = "kotest.framework.testname.append.tags"

   /**
    * Controls whether classes will inherit tags from their supertypes. Default false
    */
   internal const val TAG_INHERITANCE = "kotest.framework.tag.inheritance"

   /**
    * Controls the [io.kotest.core.names.DuplicateTestNameMode] mode.
    */
   internal const val DUPLICATE_TEST_NAME_MODE = "kotest.framework.testname.duplicate.mode"

   /**
    * Controls the [SpecExecutionOrder] mode.
    */
   internal const val SPEC_EXECUTION_ORDER = "kotest.framework.spec.execution.order"

   /**
    * Sets [io.kotest.core.config.AbstractProjectConfig.randomOrderSeed], the seed used when
    * randomizing the order of specs and of the root tests within a spec.
    */
   internal const val RANDOM_ORDER_SEED = "kotest.framework.random.order.seed"

   /**
    * Controls the [io.kotest.engine.concurrency.ConcurrencyOrder] mode.
    */
   internal const val CONCURRENCY_ORDER = "kotest.framework.concurrency.order"

   /**
    * If set to true, then private classes will not be included in the test plan.
    */
   internal const val IGNORE_PRIVATE_CLASSES = "kotest.framework.discovery.ignore.private.classes"

   /**
    * When set to "true" (via system property or environment variable), all test-enabled extensions
    * will return enabled regardless of any configuration, tags, or annotations that would
    * otherwise disable the test or spec.
    *
    * This is used by the IntelliJ plugin when running a specific test from the IDE, so that
    * tests marked as disabled (via @Ignored, @DisabledIf, tags, etc.) are still executed.
    */
   const val KOTEST_TEST_ENABLED_OVERRIDE = "KOTEST_TEST_ENABLED_OVERRIDE"

   /**
    * When set, identifies the enclosing regular (non-data-test) containers of a target data test
    * as a `" -- "`-separated path of raw container names (e.g. `"parent context -- child context"`).
    * Container names are written as the user entered them, with no spec-style prefixes like `"Given: "`.
    *
    * During tag filtering, a container with no explicit tags that would otherwise be excluded is
    * allowed to run if its own path from the spec root matches one of the named containers in this
    * value. That is, if it is one of the containers listed in the path, whether outermost or innermost.
    * For example, given `"parent context -- child context"`, both `context("parent context")` (outer)
    * and `context("child context")` (inner) are allowed through, but a sibling `describe("other")` is not.
    *
    * This is set by the IntelliJ plugin run producers when the user clicks to run a specific data
    * test nested inside regular containers, so the engine can traverse into those containers and
    * discover the target data test without running any sibling containers along the way.
    */
   internal const val KOTEST_DATA_TEST_ANCESTOR_PATH = "KOTEST_DATA_TEST_ANCESTOR_PATH"
}
