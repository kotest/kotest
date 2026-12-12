package io.kotest.engine.reports

import io.kotest.common.reflection.bestName
import io.kotest.core.test.TestCase
import io.kotest.engine.errors.ExtensionExceptionExtractor
import io.kotest.engine.names.UniqueNames
import io.kotest.engine.test.CapturedOutput
import io.kotest.engine.test.TestResult
import io.kotest.engine.test.TestResultBuilder
import nl.adaptivity.xmlutil.core.XmlVersion
import nl.adaptivity.xmlutil.serialization.XML
import kotlin.reflect.KClass
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * @target the Kotlin KMP target this report is generated for. If set will be prefixed to each test name.
 */
class JUnitXmlReportGenerator(
   private val clock: Clock,
   private val includeStackTraces: Boolean,
   private val hostname: String?,
   private val target: String?,
) {

   private val xml = XML {
      indentString = "  "
      xmlVersion = XmlVersion.XML10
   }

   fun xml(spec: KClass<*>, tests: Map<TestCase, TestResult>): String = xml(spec, tests, emptyMap())

   /**
    * @param outputs the captured output of tests, written as each test's `system-out` and `system-err`.
    */
   fun xml(spec: KClass<*>, tests: Map<TestCase, TestResult>, outputs: Map<TestCase, CapturedOutput>): String =
      xml(spec, tests, outputs, null)

   /**
    * @param outputs the captured output of tests, written as each test's `system-out` and `system-err`.
    * @param specError the error of the spec itself, such as a failed `beforeSpec` or `afterSpec`, or null.
    *                  It is written as a placeholder test case per callback error, named after the callback,
    *                  as the JUnit Platform runner reports it (see [ExtensionExceptionExtractor]).
    */
   fun xml(
      spec: KClass<*>,
      tests: Map<TestCase, TestResult>,
      outputs: Map<TestCase, CapturedOutput>,
      specError: Throwable?,
   ): String {
      val testsuite = generate(spec, tests, outputs, specError)
      return xml.encodeToString(TestSuite.serializer(), testsuite)
   }

   private fun generate(
      spec: KClass<*>,
      tests: Map<TestCase, TestResult>,
      outputs: Map<TestCase, CapturedOutput>,
      specError: Throwable?,
   ): TestSuite {
      val now = clock.now()
      // Instant.toString() is ISO-8601 in UTC, always ending in 'Z', and only contains a '.' when there
      // is a sub-second component. Drop fractional seconds while preserving the 'Z' UTC designator.
      val timestamp = Instant.fromEpochSeconds(now.epochSeconds).toString()
      val placeholders = specErrorPlaceholders(spec, specError)
      val results = tests.values + placeholders.map { it.second }
      return TestSuite(
         name = spec.bestName(),
         tests = results.size,
         failures = results.count { it.isFailure },
         errors = results.count { it.isError },
         skipped = results.count { it.isIgnored },
         timestamp = timestamp,
         hostname = hostname ?: "",
         time = results.sumOf { it.duration.inWholeMilliseconds / 1_000.0 },
         cases = tests.map { (test, result) ->
            testCaseElement(spec, test.descriptor.path().value, result, outputs[test])
         } + placeholders.map { (path, result) -> testCaseElement(spec, path, result, null) }
      )
   }

   private fun testCaseElement(spec: KClass<*>, path: String, result: TestResult, output: CapturedOutput?) =
      TestCaseElement(
         classname = spec.bestName(),
         name = if (target == null) path else "[${target}] $path",
         time = result.duration.inWholeMilliseconds / 1_000.0,
         error = errorElementOrNull(result),
         failure = failureElementOrNull(result),
         skipped = skippedElementOrNull(result),
         systemOut = output?.stdout?.takeIf { it.isNotEmpty() }?.let { SystemOutElement(it) },
         systemErr = output?.stderr?.takeIf { it.isNotEmpty() }?.let { SystemErrElement(it) },
      )

   /**
    * One placeholder per callback error in [specError], as a test path and result. Each is named after
    * the callback that failed, made unique as the JUnit Platform runner does, and fails with the
    * unwrapped error: a failure for an [AssertionError], else an error.
    */
   private fun specErrorPlaceholders(spec: KClass<*>, specError: Throwable?): List<Pair<String, TestResult>> {
      if (specError == null) return emptyList()
      val names = mutableSetOf<String>()
      return ExtensionExceptionExtractor.flatten(specError).map {
         val (name, cause) = ExtensionExceptionExtractor.resolve(it)
         val unique = UniqueNames.unique(name, names) { s, k -> "$s ($k)" } ?: name
         names.add(unique)
         "${spec.bestName()}/$unique" to TestResultBuilder.builder().withError(cause).build()
      }
   }

   private fun failureElementOrNull(result: TestResult): FailureElement? {
      return when (result) {
         is TestResult.Failure -> FailureElement(
            message = result.cause.message ?: "",
            type = result.cause::class.simpleName ?: "",
            stack = if (includeStackTraces) result.cause.stackTraceToString() else null,
         )

         else -> null
      }
   }

   private fun errorElementOrNull(result: TestResult): ErrorElement? {
      return when (result) {
         is TestResult.Error -> ErrorElement(
            message = result.cause.message ?: "",
            type = result.cause::class.simpleName ?: "",
            stack = if (includeStackTraces) result.cause.stackTraceToString() else null,
         )

         else -> null
      }
   }

   private fun skippedElementOrNull(result: TestResult): SkippedElement? {
      return when (result) {
         is TestResult.Ignored -> SkippedElement(message = result.reason)
         else -> null
      }
   }

}
