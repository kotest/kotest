package com.sksamuel.kotest.engine.listener

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.listener.printlnThrowableTree
import io.kotest.matchers.shouldBe

/**
 * The layout of a failure's causes and suppressed exceptions as printed by the console listener,
 * with frames supplied by the test so the output is the same on every platform.
 */
class ThrowableTreeTest : FunSpec({

   fun render(
      error: Throwable,
      padding: Int = 0,
      unwrap: (Throwable) -> Throwable = { it },
      frames: (Throwable) -> List<String> = { emptyList() },
   ): List<String> {
      val lines = mutableListOf<String>()
      printlnThrowableTree(error, padding, unwrap, println = { lines.add(it.withoutAnsi()) }, frames = frames)
      return lines
   }

   test("without frames, the cause chain and suppressed exceptions should be printed as captions") {
      val cause = IllegalStateException("duplicate key")
      val error = RuntimeException("save failed", cause)
      error.addSuppressed(IllegalArgumentException("cleanup failed"))
      render(error) shouldBe listOf(
         "  Suppressed: ${IllegalArgumentException("cleanup failed")}",
         "Caused by: $cause",
      )
   }

   test("a failure with no cause or suppressed exceptions should print only its frames") {
      val error = AssertionError("plain")
      render(error) shouldBe emptyList()
      render(error, frames = { listOf("a()", "b()") }) shouldBe listOf("  a()", "  b()")
   }

   test("frames shared with the enclosing trace should be elided") {
      val cause = IllegalStateException("duplicate key")
      val error = RuntimeException("save failed", cause)
      val frames = mapOf<Throwable, List<String>>(
         error to listOf("wrap()", "test()", "engine()"),
         cause to listOf("save()", "wrap()", "test()", "engine()"),
      )
      render(error, padding = 4, frames = { frames.getValue(it) }) shouldBe listOf(
         "      wrap()",
         "      test()",
         "      engine()",
         "    Caused by: $cause",
         "      save()",
         "      ... 3 more",
      )
   }

   test("suppressed exceptions of an unwrapped copy should be printed with those of the original") {
      val original = AssertionError("failed")
      original.addSuppressed(IllegalStateException("on the original"))
      val copy = AssertionError("failed", original)
      copy.addSuppressed(IllegalArgumentException("on the copy"))
      val unwrap = { e: Throwable -> if (e === copy) original else e }
      render(copy, unwrap = unwrap) shouldBe listOf(
         "  Suppressed: ${IllegalStateException("on the original")}",
         "  Suppressed: ${IllegalArgumentException("on the copy")}",
      )
      render(RuntimeException("outer", copy), unwrap = unwrap) shouldBe listOf(
         "Caused by: $original",
         "  Suppressed: ${IllegalStateException("on the original")}",
         "  Suppressed: ${IllegalArgumentException("on the copy")}",
      )
   }

   test("a suppressed exception shared by an unwrapped copy and the original should be printed once") {
      val shared = IllegalStateException("shared")
      val original = AssertionError("failed").apply { addSuppressed(shared) }
      val copy = AssertionError("failed", original).apply { addSuppressed(shared) }
      render(copy, unwrap = { if (it === copy) original else it }) shouldBe listOf("  Suppressed: $shared")
   }

   test("a cause with a multi-line message should keep each line") {
      val cause = IllegalStateException("line one\nline two")
      render(RuntimeException("outer", cause), padding = 2) shouldBe
         "Caused by: $cause".lines().map { "  $it" }
   }
})

private fun String.withoutAnsi(): String = replace(Regex("\u001B\\[[;\\d]*m"), "")
