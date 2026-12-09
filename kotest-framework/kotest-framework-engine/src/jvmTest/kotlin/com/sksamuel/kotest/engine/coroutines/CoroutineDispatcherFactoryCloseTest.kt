package com.sksamuel.kotest.engine.coroutines

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.Spec
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.coroutines.CoroutineDispatcherFactory
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.util.concurrent.atomic.AtomicInteger

private class CountingCloseFactory(private val failOnClose: Boolean = false) : CoroutineDispatcherFactory {
   val closeCount = AtomicInteger()
   override suspend fun <T> withDispatcher(spec: Spec, f: suspend () -> T): T = f()
   override suspend fun <T> withDispatcher(testCase: TestCase, f: suspend () -> T): T = f()
   override fun close() {
      closeCount.incrementAndGet()
      if (failOnClose) error("boom on close")
   }
}

private val specLevelFactory = CountingCloseFactory()

private class SpecWithOneTest : FunSpec({
   test("a") {}
})

private class SpecWithOwnFactory : FunSpec({
   coroutineDispatcherFactory = specLevelFactory
   test("a") {}
})

class CoroutineDispatcherFactoryCloseTest : FunSpec({

   test("the project config's factory is closed once after all specs complete") {
      val factory = CountingCloseFactory()
      val result = TestEngineLauncher()
         .withProjectConfig(object : AbstractProjectConfig() {
            override val coroutineDispatcherFactory = factory
         })
         .withSpecRefs(SpecRef.Reference(SpecWithOneTest::class), SpecRef.Reference(SpecWithOneTest::class))
         .execute()

      result.errors.shouldBeEmpty()
      factory.closeCount.get() shouldBe 1
   }

   test("an error thrown by close is reported as an engine error") {
      val factory = CountingCloseFactory(failOnClose = true)
      val result = TestEngineLauncher()
         .withProjectConfig(object : AbstractProjectConfig() {
            override val coroutineDispatcherFactory = factory
         })
         .withSpecRefs(SpecRef.Reference(SpecWithOneTest::class))
         .execute()

      result.errors.map { it.message } shouldContainExactly listOf("boom on close")
   }

   test("a spec level factory is not closed by the engine") {
      TestEngineLauncher()
         .withSpecRefs(SpecRef.Reference(SpecWithOwnFactory::class))
         .execute()

      specLevelFactory.closeCount.get() shouldBe 0
   }
})
