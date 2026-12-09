package com.sksamuel.kotest.engine.listener

import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.ConsoleTestEngineListener
import io.kotest.engine.listener.printlnStackTrace
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.reflect.KClass

/**
 * The console listener prints the cause chain and suppressed exceptions of a failure, not only
 * the failure's own message and frames.
 */
class ConsoleTestEngineListenerCausesTest : FunSpec({

   test("a failure's cause should be printed") {
      val out = runWithConsole(WrappedFailureSpec::class)
      out shouldContain "save failed"
      out shouldContain "Caused by: java.lang.IllegalStateException: duplicate key"
   }

   test("a failure's suppressed exceptions should be printed") {
      val out = runWithConsole(SuppressedFailureSpec::class)
      out shouldContain "Suppressed: java.lang.IllegalArgumentException: cleanup failed"
   }

   test("the error of a failed spec callback should be printed") {
      val out = runWithConsole(AfterSpecFailureSpec::class)
      out shouldContain "Caused by: java.lang.IllegalStateException: afterSpec failed"
   }

   test("frames a cause shares with the failure it caused should be elided") {
      val out = runWithConsole(WrappedFailureSpec::class)
      out shouldContain Regex("""\.\.\. \d+ more""")
   }

   test("a cause chain with a cycle should be printed once") {
      val out = runWithConsole(CyclicCauseSpec::class)
      out shouldContain "Caused by: [CIRCULAR REFERENCE: java.lang.RuntimeException: first]"
      Regex("""Caused by: java\.lang\.RuntimeException: second""").findAll(out).count() shouldBe 1
   }

   // recovered copies are unwrapped one level, as kotlinx.coroutines does, so a cycle made only of
   // copies is still caught by the circular reference check rather than unwrapped forever
   test("a cause chain with a cycle of recovered coroutine copies should be printed once") {
      val boundary = arrayOf(StackTraceElement("_COROUTINE._BOUNDARY", "_", "CoroutineDebugging.kt", 42))
      val first = RuntimeException("first").apply { stackTrace = boundary }
      val second = RuntimeException("second", first).apply { stackTrace = boundary }
      first.initCause(second)
      val out = captureStdout { printlnStackTrace(first, 0) }
      out shouldContain "Caused by: [CIRCULAR REFERENCE: java.lang.RuntimeException:"
   }

   // the engine attaches suppressed exceptions, such as the TestCaseOrder.Random seed, to the error it receives,
   // which under stack trace recovery is the recovered copy rather than the original
   test("suppressed exceptions added to a recovered coroutine copy should be printed") {
      val boundary = arrayOf(StackTraceElement("_COROUTINE._BOUNDARY", "_", "CoroutineDebugging.kt", 42))
      val original = AssertionError("failed")
      val copy = AssertionError("failed", original).apply {
         stackTrace = boundary
         addSuppressed(IllegalStateException("seed"))
      }
      val out = captureStdout { printlnStackTrace(copy, 0) }
      out shouldContain "Suppressed: java.lang.IllegalStateException: seed"
      out shouldNotContain "Caused by:"
   }

   // with stack trace recovery, which assertions enable in Gradle's test task, a test failure arrives as a
   // copy whose cause is the original, and the copy should not be printed as a cause of the original
   test("a failure without a cause or suppressed exceptions should print neither") {
      val out = runWithConsole(PlainFailureSpec::class)
      out shouldContain "plain failure"
      out shouldNotContain "Caused by:"
      out shouldNotContain "Suppressed:"
   }
})

private suspend fun runWithConsole(spec: KClass<out FunSpec>): String = captureStdout {
   TestEngineLauncher()
      .withListener(ConsoleTestEngineListener())
      .withSpecRefs(SpecRef.Reference(spec))
      .execute()
}

private inline fun captureStdout(block: () -> Unit): String {
   val original = System.out
   val buffer = ByteArrayOutputStream()
   System.setOut(PrintStream(buffer, true))
   try {
      block()
   } finally {
      System.setOut(original)
   }
   // strip ANSI styling
   return buffer.toString().replace(Regex("\u001B\\[[;\\d]*m"), "")
}

private fun save(): Nothing = throw IllegalStateException("duplicate key")

private class WrappedFailureSpec : FunSpec({
   test("wrapped") {
      try {
         save()
      } catch (e: IllegalStateException) {
         throw RuntimeException("save failed", e)
      }
   }
})

private class SuppressedFailureSpec : FunSpec({
   test("suppressed") {
      val error = AssertionError("assertion failed")
      error.addSuppressed(IllegalArgumentException("cleanup failed"))
      throw error
   }
})

private class AfterSpecFailureSpec : FunSpec({
   afterSpec { throw IllegalStateException("afterSpec failed") }
   test("passes") { }
})

private class CyclicCauseSpec : FunSpec({
   test("cyclic") {
      val first = RuntimeException("first")
      val second = RuntimeException("second", first)
      first.initCause(second)
      throw first
   }
})

private class PlainFailureSpec : FunSpec({
   test("plain") { throw AssertionError("plain failure") }
})
