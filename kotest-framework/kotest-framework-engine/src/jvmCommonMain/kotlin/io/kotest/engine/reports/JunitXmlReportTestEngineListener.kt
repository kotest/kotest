package io.kotest.engine.reports

import io.kotest.common.reflection.bestName
import io.kotest.core.spec.SpecRef
import io.kotest.core.test.TestCase
import io.kotest.engine.listener.TestEngineInitializedContext
import io.kotest.engine.listener.TestEngineListener
import io.kotest.engine.test.CapturedOutput
import io.kotest.engine.test.TestResult
import java.io.File
import kotlin.reflect.KClass
import kotlin.time.Clock

class JunitXmlReportTestEngineListener(
   private val testReportsDir: String,
   hostname: String?,
   target: String?
) : TestEngineListener {

   private val generator = JUnitXmlReportGenerator(
      clock = Clock.System,
      includeStackTraces = true,
      hostname = hostname,
      target = target,
   )

   private val results = mutableMapOf<TestCase, TestResult>()
   private val outputs = mutableMapOf<TestCase, CapturedOutput>()

   override suspend fun engineStarted() {}

   override suspend fun engineInitialized(context: TestEngineInitializedContext) {}

   override suspend fun engineFinished(t: List<Throwable>) {}

   override suspend fun specStarted(ref: SpecRef) {}

   override suspend fun specIgnored(kclass: KClass<*>, reason: String?) {}

   override suspend fun specFinished(ref: SpecRef, result: TestResult) {
      val specName = ref.kclass.bestName()
      val testFile = "TEST-${specName}.xml"
      val xml = generator.xml(ref.kclass, results, outputs, result.errorOrNull)
      writeFile(testReportsDir, testFile, xml)
      // clear the accumulated results so the next spec's report only contains its own tests
      results.clear()
      outputs.clear()
   }

   override suspend fun testStarted(testCase: TestCase) {}

   override suspend fun testIgnored(testCase: TestCase, reason: String?) {
      results[testCase] = TestResult.Ignored(reason)
   }

   override suspend fun testFinished(testCase: TestCase, result: TestResult) {
      results[testCase] = result
   }

   override suspend fun testOutputCaptured(testCase: TestCase, output: CapturedOutput) {
      outputs[testCase] = output
   }

   fun writeFile(baseDir: String, filename: String, contents: String) {
      val dir = File(baseDir)
      dir.mkdirs()
      File(dir, filename).writeText(contents)
   }
}
