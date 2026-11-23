package com.sksamuel.kotest.engine.test.output

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.test.CapturedOutput
import io.kotest.engine.test.output.StandardStreamCapture
import io.kotest.engine.test.output.TestOutputBuffer
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import kotlin.concurrent.thread

class TestOutputBufferTest : FunSpec() {
   init {

      test("a zero limit retains nothing, however many writes there are") {
         val buffer = TestOutputBuffer(0)
         repeat(10_000) { buffer.add(CapturedOutput.Stream.Out, "line\n".toByteArray(), 0, 5) }

         buffer.retainedWrites() shouldBe 0
         val output = buffer.toCapturedOutput()
         output.chunks.shouldBeEmpty()
         output.truncated.shouldBeTrue()
      }

      test("concurrent writers near the limit never evict more than needed") {
         // the limit holds exactly one write, so every write evicts one. Evicting only what's needed means the
         // buffer is never empty once the first write is in; over-eviction empties it, if only for a moment
         repeat(20) {
            val buffer = TestOutputBuffer(10)
            val bytes = "0123456789".toByteArray()
            buffer.add(CapturedOutput.Stream.Out, bytes, 0, bytes.size)
            val start = CyclicBarrier(17)
            val writers = List(16) {
               thread {
                  start.await()
                  repeat(20_000) { buffer.add(CapturedOutput.Stream.Out, bytes, 0, bytes.size) }
               }
            }
            var sawEmpty = false
            val sampler = thread {
               start.await()
               while (writers.any { it.isAlive }) if (buffer.retainedWrites() == 0) sawEmpty = true
            }
            writers.forEach { it.join() }
            sampler.join()
            sawEmpty shouldBe false
            buffer.retainedBytes() shouldBe 10L
         }
      }

      test("a test that races the install never sees the old System.out") {
         repeat(200) {
            val original = System.out
            val sawOriginal = mutableListOf<Boolean>()
            StandardStreamCapture.withEngineScope {
               val start = CyclicBarrier(8)
               val done = CountDownLatch(8)
               List(8) {
                  thread {
                     start.await()
                     StandardStreamCapture.ensureInstalled()
                     val stillOriginal = System.out === original
                     synchronized(sawOriginal) { sawOriginal.add(stillOriginal) }
                     done.countDown()
                  }
               }
               done.await()
            }
            sawOriginal shouldBe List(8) { false }
            System.out shouldBe original
         }
      }
   }
}
