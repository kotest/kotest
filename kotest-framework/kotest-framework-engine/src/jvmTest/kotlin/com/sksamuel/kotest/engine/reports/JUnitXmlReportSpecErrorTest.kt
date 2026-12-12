package com.sksamuel.kotest.engine.reports

import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.extensions.ExtensionException
import io.kotest.engine.extensions.MultipleExceptions
import io.kotest.engine.reports.JUnitXmlReportGenerator
import io.kotest.engine.reports.JunitXmlReportTestEngineListener
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.readText
import kotlin.reflect.KClass

/**
 * A spec-level error, such as a failed `afterSpec`, is reported in the spec's JUnit XML report as a
 * placeholder test case, as the JUnit Platform runner reports it.
 */
class JUnitXmlReportSpecErrorTest : FunSpec({

   val generator = JUnitXmlReportGenerator(clock = FixedClock(), includeStackTraces = false, hostname = "localhost", target = null)
   val specName = JUnitXmlReportSpecErrorTest::class.qualifiedName

   test("a spec error should be reported as a placeholder test case named after the callback that failed") {
      val error = ExtensionException.AfterSpecException(IllegalStateException("boom"))
      val xml = generator.xml(JUnitXmlReportSpecErrorTest::class, emptyMap(), emptyMap(), error)
      xml shouldContain """<testsuite name="$specName" tests="1" failures="0" errors="1" skipped="0""""
      xml shouldContain """<testcase name="$specName/After Spec Error" classname="$specName" time="0.0">"""
      xml shouldContain """<error message="boom" type="IllegalStateException" />"""
   }

   test("a spec error that is an AssertionError should be reported as a failure") {
      val error = ExtensionException.BeforeSpecException(AssertionError("expected"))
      val xml = generator.xml(JUnitXmlReportSpecErrorTest::class, emptyMap(), emptyMap(), error)
      xml shouldContain """tests="1" failures="1" errors="0""""
      xml shouldContain """<testcase name="$specName/Before Spec Error""""
      xml shouldContain """<failure message="expected" type="AssertionError" />"""
   }

   test("each of multiple spec errors should get its own placeholder test case with a unique name") {
      val error = MultipleExceptions(
         listOf(
            ExtensionException.AfterSpecException(IllegalStateException("first")),
            ExtensionException.AfterSpecException(IllegalStateException("second")),
         )
      )
      val xml = generator.xml(JUnitXmlReportSpecErrorTest::class, emptyMap(), emptyMap(), error)
      xml shouldContain """tests="2" failures="0" errors="2""""
      xml shouldContain """<testcase name="$specName/After Spec Error" """
      xml shouldContain """<testcase name="$specName/After Spec Error (1)" """
      xml shouldContain """message="first""""
      xml shouldContain """message="second""""
   }

   test("a failed afterSpec should appear in the report written by the listener, alongside the passed tests") {
      val xml = runAndReadReport(AfterSpecFailureSpec::class)
      xml shouldContain """tests="3" failures="0" errors="1""""
      xml shouldContain "AfterSpecFailureSpec/a passes"
      xml shouldContain "AfterSpecFailureSpec/After Spec Error"
      xml shouldContain """message="could not drop test schema""""
   }

   test("a spec that fails to instantiate should appear in the report written by the listener") {
      val xml = runAndReadReport(InstantiationFailureSpec::class)
      xml shouldContain """errors="1""""
      xml shouldContain "cannot construct"
   }

   test("a spec without an error should have no placeholder test case") {
      val xml = runAndReadReport(PassingSpec::class)
      xml shouldContain """tests="1" failures="0" errors="0""""
      xml shouldNotContain "Error\""
   }
})

private suspend fun runAndReadReport(spec: KClass<out FunSpec>): String {
   val dir = createTempDirectory("kotest-xml")
   try {
      TestEngineLauncher()
         .withListener(JunitXmlReportTestEngineListener(dir.toString(), "localhost", null))
         .withSpecRefs(SpecRef.Reference(spec))
         .execute()
      return dir.resolve("TEST-${spec.qualifiedName}.xml").readText()
   } finally {
      @OptIn(kotlin.io.path.ExperimentalPathApi::class)
      dir.deleteRecursively()
   }
}

private class AfterSpecFailureSpec : FunSpec({
   afterSpec { error("could not drop test schema") }
   test("a passes") { }
   test("b passes") { }
})

private class InstantiationFailureSpec : FunSpec() {
   init {
      error("cannot construct")
   }
}

private class PassingSpec : FunSpec({
   test("passes") { }
})
