package com.sksamuel.kotest.engine.factory

import io.kotest.core.NamedTag
import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.extensions.SpecExtension
import io.kotest.core.extensions.TagExtension
import io.kotest.core.spec.InvalidDslException
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.core.spec.style.funSpec
import io.kotest.core.test.AssertionMode
import io.kotest.core.test.config.TestConfig
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.concurrency.TestExecutionMode
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.engine.tags.TagExpression
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.Collections

class IncludeFactoryInContainerTest : FunSpec({

   test("include(factory) inside FunSpec context executes factory tests as children of that container") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(FunSpecContextIncludeSpec::class))
         .execute()

      collector.tests.keys.map { it.descriptor.path().value } shouldContainExactly listOf(
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/before",
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/serialization tests -- should serialize",
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/serialization tests -- should deserialize",
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/serialization tests -- sibling",
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/serialization tests",
         "com.sksamuel.kotest.engine.factory.FunSpecContextIncludeSpec/after",
      )
      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
   }

   test("include(prefix, factory) inside a container prefixes each factory test name") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(PrefixedContainerIncludeSpec::class))
         .execute()

      collector.tests.keys.map { it.descriptor.path().value } shouldContainExactly listOf(
         "com.sksamuel.kotest.engine.factory.PrefixedContainerIncludeSpec/serialization -- Foo serialize",
         "com.sksamuel.kotest.engine.factory.PrefixedContainerIncludeSpec/serialization -- Foo deserialize",
         "com.sksamuel.kotest.engine.factory.PrefixedContainerIncludeSpec/serialization -- Bar serialize",
         "com.sksamuel.kotest.engine.factory.PrefixedContainerIncludeSpec/serialization -- Bar deserialize",
         "com.sksamuel.kotest.engine.factory.PrefixedContainerIncludeSpec/serialization",
      )
      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
   }

   test("factory callbacks apply only to factory tests and nested children, not siblings or enclosing container") {
      callbackEvents.clear()
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(FactoryCallbackIsolationInContainerSpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      callbackEvents shouldContainExactly listOf(
         "container-beforeEach:before-sibling",
         "test:before-sibling",
         "container-afterEach:before-sibling",
         "factory-beforeContainer:inner",
         "factory-beforeTest:inner",
         "container-beforeEach:leaf",
         "factory-beforeEach:leaf",
         "factory-beforeTest:leaf",
         "test:leaf",
         "factory-afterTest:leaf",
         "factory-afterEach:leaf",
         "container-afterEach:leaf",
         "factory-afterTest:inner",
         "factory-afterContainer:inner",
         "container-beforeEach:after-sibling",
         "test:after-sibling",
         "container-afterEach:after-sibling",
         "test:root-sibling",
      )
   }

   test("including the same factory instance in multiple containers invokes its callbacks once per test") {
      reusedFactoryEvents.clear()
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(ReusedFactoryInstanceInContainersSpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      reusedFactoryEvents shouldContainExactly listOf(
         "before:a",
         "test:a",
         "after:a",
         "before:a",
         "test:a",
         "after:a",
      )
   }

   test("two distinct factories included in the same container isolate callbacks to their own tests") {
      twoFactoriesEvents.clear()
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(TwoFactoriesInSameContainerSpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      twoFactoriesEvents shouldContainExactly listOf(
         "f1-before:t1",
         "f1-test:t1",
         "f2-before:t2",
         "f2-test:t2",
      )
   }

   test("tags, assertionMode, and xtest config are respected for factory tests included in containers") {
      val collector = CollectingTestEngineListener()
      val config = object : AbstractProjectConfig() {
         override val extensions = listOf(
            TagExtension { TagExpression.include(ContainerIncludeTag).exclude(FactoryExcludeTag) }
         )
      }

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(ConfigAndTagsInContainerIncludeSpec::class))
         .withProjectConfig(config)
         .execute()

      collector.result("inherited-tag-pass")!!.isSuccess.shouldBeTrue()
      collector.result("excluded-by-factory-tag")!!.isIgnored.shouldBeTrue()
      collector.result("disabled-test")!!.isIgnored.shouldBeTrue()
      collector.result("strict-no-assertions")!!.isErrorOrFailure.shouldBeTrue()
   }

   test("autoClose called in a factory test included in a container closes on spec completion") {
      containerFactoryClosed = false
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(AutoCloseInContainerFactorySpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      containerFactoryClosed shouldBe true
   }

   test("works in DescribeSpec, ShouldSpec, and nested containers") {
      val describeCollector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(describeCollector)
         .withSpecRefs(SpecRef.Reference(DescribeSpecContainerIncludeSpec::class))
         .execute()

      describeCollector.tests.keys.map { it.descriptor.path().value } shouldContainExactly listOf(
         "com.sksamuel.kotest.engine.factory.DescribeSpecContainerIncludeSpec/outer -- inner -- from factory",
         "com.sksamuel.kotest.engine.factory.DescribeSpecContainerIncludeSpec/outer -- inner",
         "com.sksamuel.kotest.engine.factory.DescribeSpecContainerIncludeSpec/outer",
      )
      describeCollector.tests.values.all { it.isSuccess }.shouldBeTrue()

      val shouldCollector = CollectingTestEngineListener()
      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(shouldCollector)
         .withSpecRefs(SpecRef.Reference(ShouldSpecContainerIncludeSpec::class))
         .execute()

      shouldCollector.tests.keys.map { it.descriptor.path().value } shouldContainExactly listOf(
         "com.sksamuel.kotest.engine.factory.ShouldSpecContainerIncludeSpec/group -- from factory",
         "com.sksamuel.kotest.engine.factory.ShouldSpecContainerIncludeSpec/group",
      )
      shouldCollector.tests.values.all { it.isSuccess }.shouldBeTrue()
   }

   test("works across SingleInstance, InstancePerRoot, InstancePerLeaf, and InstancePerTest isolation modes") {
      listOf(
         IsolationMode.SingleInstance to SingleInstanceContainerIncludeSpec::class,
         IsolationMode.InstancePerRoot to InstancePerRootContainerIncludeSpec::class,
         IsolationMode.InstancePerLeaf to InstancePerLeafContainerIncludeSpec::class,
         IsolationMode.InstancePerTest to InstancePerTestContainerIncludeSpec::class,
      ).forEach { (_, specClass) ->
         isolationEvents.clear()
         val collector = CollectingTestEngineListener()

         TestEngineLauncher()
         .withoutEnvFilters()
            .withListener(collector)
            .withSpecRefs(SpecRef.Reference(specClass))
            .execute()

         collector.tests.values.all { it.isSuccess }.shouldBeTrue()
         isolationEvents shouldContainExactly listOf("before:t1", "t1", "before:t2", "t2")
      }
   }

   test("sibling containers including factories concurrently do not lose the factory extensions") {
      concurrentIncludeEvents.clear()
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(ConcurrentContainersIncludeSpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      concurrentIncludeEvents.sorted() shouldContainExactly listOf(
         "f1:t1",
         "f2:t2",
         "f3:t3",
         "f4:t4",
         "f5:t5",
         "f6:t6",
         "f7:t7",
         "f8:t8",
      )
   }

   test("calling include inside a leaf test still throws InvalidDslException") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(IncludeInsideLeafTestSpec::class))
         .execute()

      val result = collector.result("leaf")!!
      result.isErrorOrFailure.shouldBeTrue()
      result.errorOrNull.shouldBeInstanceOf<InvalidDslException>()
   }

   test("registering callbacks after include in a container still throws InvalidDslException") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(CallbackAfterIncludeInContainerSpec::class))
         .execute()

      val result = collector.result("outer")!!
      result.isErrorOrFailure.shouldBeTrue()
      val error = result.errorOrNull.shouldBeInstanceOf<InvalidDslException>()
      error.message shouldContain "Cannot register callbacks after a test has been defined"
   }

   test("including a factory that registers beforeSpec in a container throws InvalidDslException") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(BeforeSpecFactoryInContainerSpec::class))
         .execute()

      val result = collector.result("outer")!!
      result.isErrorOrFailure.shouldBeTrue()
      val error = result.errorOrNull.shouldBeInstanceOf<InvalidDslException>()
      error.message shouldContain "beforeSpec"
   }

   test("including a factory that registers a SpecExtension in a container throws InvalidDslException") {
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(SpecExtensionFactoryInContainerSpec::class))
         .execute()

      val result = collector.result("outer")!!
      result.isErrorOrFailure.shouldBeTrue()
      val error = result.errorOrNull.shouldBeInstanceOf<InvalidDslException>()
      error.message shouldContain "SpecExtension"
   }

   test("including a factory that registers afterSpec in a container still runs the callback at spec end") {
      afterSpecEvents.clear()
      val collector = CollectingTestEngineListener()

      TestEngineLauncher()
         .withoutEnvFilters()
         .withListener(collector)
         .withSpecRefs(SpecRef.Reference(AfterSpecFactoryInContainerSpec::class))
         .execute()

      collector.tests.values.all { it.isSuccess }.shouldBeTrue()
      afterSpecEvents shouldContainExactly listOf("afterSpec ran")
   }
})

private val ContainerIncludeTag = NamedTag("ContainerIncludeTag")
private val FactoryExcludeTag = NamedTag("FactoryExcludeTag")

private fun simpleSerializationFactory() = funSpec {
   test("should serialize") { 1 shouldBe 1 }
   test("should deserialize") { 2 shouldBe 2 }
}

private class FunSpecContextIncludeSpec : FunSpec({
   test("before") { 1 shouldBe 1 }
   context("serialization tests") {
      include(simpleSerializationFactory())
      test("sibling") { 3 shouldBe 3 }
   }
   test("after") { 4 shouldBe 4 }
})

private fun prefixedSerializationFactory() = funSpec {
   test("serialize") { 1 shouldBe 1 }
   test("deserialize") { 2 shouldBe 2 }
}

private class PrefixedContainerIncludeSpec : FunSpec({
   context("serialization") {
      include("Foo", prefixedSerializationFactory())
      include("Bar", prefixedSerializationFactory())
   }
})

private val callbackEvents = mutableListOf<String>()

private val callbackFactory = funSpec {
   beforeContainer { callbackEvents.add("factory-beforeContainer:${it.name.name}") }
   afterContainer { callbackEvents.add("factory-afterContainer:${it.a.name.name}") }
   beforeEach { callbackEvents.add("factory-beforeEach:${it.name.name}") }
   afterEach { callbackEvents.add("factory-afterEach:${it.a.name.name}") }
   beforeTest { callbackEvents.add("factory-beforeTest:${it.name.name}") }
   afterTest { callbackEvents.add("factory-afterTest:${it.a.name.name}") }

   context("inner") {
      test("leaf") {
         callbackEvents.add("test:leaf")
      }
   }
}

private class FactoryCallbackIsolationInContainerSpec : FunSpec({
   context("outer") {
      beforeEach { callbackEvents.add("container-beforeEach:${it.name.name}") }
      afterEach { callbackEvents.add("container-afterEach:${it.a.name.name}") }

      test("before-sibling") { callbackEvents.add("test:before-sibling") }
      include(callbackFactory)
      test("after-sibling") { callbackEvents.add("test:after-sibling") }
   }
   test("root-sibling") { callbackEvents.add("test:root-sibling") }
})

private val reusedFactoryEvents = mutableListOf<String>()

private val reusedFactory = funSpec {
   beforeEach { reusedFactoryEvents.add("before:${it.name.name}") }
   afterEach { reusedFactoryEvents.add("after:${it.a.name.name}") }
   test("a") { reusedFactoryEvents.add("test:a") }
}

private class ReusedFactoryInstanceInContainersSpec : FunSpec({
   context("first") {
      include(reusedFactory)
   }
   context("second") {
      include(reusedFactory)
   }
})

private val twoFactoriesEvents = mutableListOf<String>()

private val firstFactory = funSpec {
   beforeEach { twoFactoriesEvents.add("f1-before:${it.name.name}") }
   test("t1") { twoFactoriesEvents.add("f1-test:t1") }
}

private val secondFactory = funSpec {
   beforeEach { twoFactoriesEvents.add("f2-before:${it.name.name}") }
   test("t2") { twoFactoriesEvents.add("f2-test:t2") }
}

private class TwoFactoriesInSameContainerSpec : FunSpec({
   context("both") {
      include(firstFactory)
      include(secondFactory)
   }
})

private val configFactory = funSpec {
   test("inherited-tag-pass") { 1 shouldBe 1 }
   test("excluded-by-factory-tag").config(tags = setOf(FactoryExcludeTag)) {
      error("should be excluded by tag")
   }
   xtest("disabled-test") { error("should be disabled") }
   test("strict-no-assertions") {
      // intentionally no assertions; enclosing container sets AssertionMode.Error
   }
}

private class ConfigAndTagsInContainerIncludeSpec : FunSpec({
   context("configured").config(
      TestConfig(
         tags = setOf(ContainerIncludeTag),
         assertionMode = AssertionMode.Error,
      )
   ) {
      include(configFactory)
   }
})

private var containerFactoryClosed = false

private class AutoCloseInContainerFactorySpec : FunSpec({
   context("closing") {
      include(
         funSpec {
            test("registers closeable") {
               autoClose(AutoCloseable { containerFactoryClosed = true })
            }
         }
      )
   }
})

private val singleTestFactory = funSpec {
   test("from factory") { 1 shouldBe 1 }
}

private class DescribeSpecContainerIncludeSpec : DescribeSpec({
   describe("outer") {
      context("inner") {
         include(singleTestFactory)
      }
   }
})

private class ShouldSpecContainerIncludeSpec : ShouldSpec({
   context("group") {
      include(singleTestFactory)
   }
})

private val isolationEvents = mutableListOf<String>()

private fun isolationFactory() = funSpec {
   beforeEach { isolationEvents.add("before:${it.name.name}") }
   test("t1") { isolationEvents.add("t1") }
   test("t2") { isolationEvents.add("t2") }
}

private class SingleInstanceContainerIncludeSpec : FunSpec({
   isolationMode = IsolationMode.SingleInstance
   context("outer") {
      include(isolationFactory())
   }
})

private class InstancePerRootContainerIncludeSpec : FunSpec({
   isolationMode = IsolationMode.InstancePerRoot
   context("outer") {
      include(isolationFactory())
   }
})

private class InstancePerLeafContainerIncludeSpec : FunSpec({
   isolationMode = IsolationMode.InstancePerLeaf
   context("outer") {
      include(isolationFactory())
   }
})

private class InstancePerTestContainerIncludeSpec : FunSpec({
   isolationMode = IsolationMode.InstancePerTest
   context("outer") {
      include(isolationFactory())
   }
})

private class IncludeInsideLeafTestSpec : FunSpec({
   test("leaf") {
      include(singleTestFactory)
   }
})

private class CallbackAfterIncludeInContainerSpec : FunSpec({
   context("outer") {
      include(singleTestFactory)
      beforeEach { }
   }
})

private val concurrentIncludeEvents = Collections.synchronizedList(mutableListOf<String>())!!

private class ConcurrentContainersIncludeSpec : FunSpec({
   testExecutionMode = TestExecutionMode.Concurrent
   (1..8).forEach { i ->
      context("container$i") {
         include(
            funSpec {
               beforeTest { concurrentIncludeEvents.add("f$i:${it.name.name}") }
               test("t$i") { }
            }
         )
      }
   }
})

private class BeforeSpecFactoryInContainerSpec : FunSpec({
   context("outer") {
      include(
         funSpec {
            beforeSpec { }
            test("t") { 1 shouldBe 1 }
         }
      )
   }
})

private class SpecExtensionFactoryInContainerSpec : FunSpec({
   context("outer") {
      include(
         funSpec {
            extension(object : SpecExtension {})
            test("t") { 1 shouldBe 1 }
         }
      )
   }
})

private val afterSpecEvents = Collections.synchronizedList(mutableListOf<String>())!!

private class AfterSpecFactoryInContainerSpec : FunSpec({
   context("outer") {
      include(
         funSpec {
            afterSpec { afterSpecEvents.add("afterSpec ran") }
            test("t") { 1 shouldBe 1 }
         }
      )
   }
})
