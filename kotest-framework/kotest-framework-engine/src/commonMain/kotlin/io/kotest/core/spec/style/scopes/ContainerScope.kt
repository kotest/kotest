package io.kotest.core.spec.style.scopes

import io.kotest.core.Tuple2
import io.kotest.core.extensions.Extension
import io.kotest.core.extensions.SpecExtension
import io.kotest.core.factory.TestFactory
import io.kotest.core.listeners.AfterContainerListener
import io.kotest.core.listeners.AfterTestListener
import io.kotest.core.listeners.BeforeContainerListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.listeners.BeforeEachListener
import io.kotest.core.listeners.TestListener
import io.kotest.core.names.TestName
import io.kotest.core.spec.AfterAny
import io.kotest.core.spec.AfterContainer
import io.kotest.core.spec.AfterEach
import io.kotest.core.spec.AfterTest
import io.kotest.core.spec.BeforeAny
import io.kotest.core.spec.BeforeContainer
import io.kotest.core.spec.BeforeEach
import io.kotest.core.spec.BeforeTest
import io.kotest.core.spec.InvalidDslException
import io.kotest.core.spec.KotestTestScope
import io.kotest.core.spec.TestDefinition
import io.kotest.core.spec.TestDefinitionBuilder
import io.kotest.core.spec.style.TestXMethod
import io.kotest.core.test.NestedTest
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestScope
import io.kotest.core.test.TestType
import io.kotest.core.test.config.TestConfig
import io.kotest.engine.config.projectConfigResolver
import io.kotest.engine.test.TestResult
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext

private val outOfOrderCallbacksException =
   InvalidDslException("Cannot register callbacks after a test has been defined. To disable this behavior set the global configuration value allowOutOfOrderCallbacks to true but be aware this can lead to subtle bugs in your tests.")

/**
 * Extends a [TestScope] with convenience methods for extensions
 * and callbacks that apply to this and nested scopes.
 */
@KotestTestScope
interface ContainerScope : TestScope {

   /**
    * Returns true if this scope has at least one registered child.
    */
   fun hasChildren(): Boolean

   private fun appendExtension(extension: Extension) {
      testCase.spec.extension(extension)
   }

   /**
    * Registers a [BeforeTest] function that executes before every test with any [TestType] in this scope.
    * Only affects tests registered after a call to this function.
    */
   fun beforeTest(f: BeforeTest) {
      beforeAny(f)
   }

   /**
    * Registers an [AfterTest] function that executes after every test with any [TestType] in this scope.
    * Only affects tests registered after a call to this function.
    */
   fun afterTest(f: AfterTest) {
      afterAny(f)
   }

   /**
    * Registers a callback executed once for this container after all tests have completed.
    *
    * This differs from [afterContainer] which is executed after each container including child containers,
    * whereas this callback is executed only for this exact container.
    */
   fun afterScope(f: suspend (TestCase) -> Unit) {
      val thisTestCase = this.testCase
      if (hasChildren()) throw outOfOrderCallbacksException
      appendExtension(object : TestListener {
         override suspend fun afterContainer(testCase: TestCase, result: TestResult) {
            if (thisTestCase.descriptor == testCase.descriptor) {
               f(testCase)
            }
         }
      })
   }

   /**
    * Registers a [BeforeAny] function that executes before every test with any [TestType] in this scope.
    */
   fun beforeAny(f: BeforeAny) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : TestListener {
         override suspend fun beforeAny(testCase: TestCase) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) f(testCase)
         }
      })
   }

   /**
    * Registers an [AfterAny] function that executes after every test with any [TestType] in this scope.
    *
    * After-any callbacks are executed in reverse order. That is callbacks registered
    * first are executed last, which allows for nested test blocks to add callbacks that run before
    * top level callbacks.
    */
   fun afterAny(f: AfterAny) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : AfterTestListener {
         override suspend fun afterAny(testCase: TestCase, result: TestResult) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) f(Tuple2(testCase, result))
         }
      })
   }

   /**
    * Registers a [BeforeContainer] function that executes before every test with
    * type [TestType.Container] in this context.
    *
    * Only affects test containers registered after a call to this function.
    */
   fun beforeContainer(f: BeforeContainer) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : BeforeContainerListener {
         override suspend fun beforeContainer(testCase: TestCase) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) {
               f(testCase)
            }
         }
      })
   }

   /**
    * Registers an [AfterContainer] function that executes after every test with
    * type [TestType.Container] in this context.
    *
    * Only affects test containers registered after a call to this function.
    *
    * After-container callbacks are executed in reverse order. That is callbacks registered
    * first are executed last, which allows for nested test blocks to add callbacks that run before
    * top level callbacks.
    */
   fun afterContainer(f: AfterContainer) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : AfterContainerListener {
         override suspend fun afterContainer(testCase: TestCase, result: TestResult) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) {
               f(Tuple2(testCase, result))
            }
         }
      })
   }

   /**
    * Registers a [BeforeEach] function that executes before every test with type [TestType.Test] in this scope.
    * Only applies to tests registered after this callback is added.
    */
   fun beforeEach(f: BeforeEach) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : BeforeEachListener {
         override suspend fun beforeEach(testCase: TestCase) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) {
               f(testCase)
            }
         }
      })
   }

   /**
    * Registers an [AfterEach] function that executes after every test with type [TestType.Test] in this scope.
    * In other words, this callback is only invoked for outer or leaf test blocks.
    *
    * Only applies to tests registered after this callback is added.
    *
    * After-each callbacks are executed in reverse order. That is callbacks registered
    * first are executed last, which allows for nested test blocks to add callbacks that run before
    * top level callbacks.
    */
   fun afterEach(f: AfterEach) {
      if (hasChildren() && !projectConfigResolver.allowOutOfOrderCallbacks()) throw outOfOrderCallbacksException
      val thisTestCase = this.testCase
      appendExtension(object : TestListener {
         override suspend fun afterEach(testCase: TestCase, result: TestResult) {
            if (thisTestCase.descriptor.isAncestorOf(testCase.descriptor)) {
               f(Tuple2(testCase, result))
            }
         }
      })
   }

   @Deprecated("Use registerTest with TestDefinitionBuilder. Deprecated since 6.2. Will be removed in 7.0")
   suspend fun registerTest(
      name: TestName,
      xmethod: TestXMethod,
      config: TestConfig?,
      type: TestType,
      test: suspend TestScope.() -> Unit,
   ) {
      registerTest(
         TestDefinitionBuilder.builder(name, type)
            .withXmethod(xmethod)
            .withConfig(config)
            .build(test)
      )
   }

   @Deprecated("Use registerTest with TestDefinitionBuilder. Deprecated since 6.2. Will be removed in 7.0")
   suspend fun registerContainer(
      name: TestName,
      xmethod: TestXMethod,
      config: TestConfig?,
      test: suspend TestScope.() -> Unit,
   ) {
      registerTest(
         TestDefinitionBuilder.builder(name, TestType.Container)
            .withXmethod(xmethod)
            .withConfig(config)
            .build(test)
      )
   }

   @Deprecated("Use registerTest with TestDefinitionBuilder. Deprecated since 6.2. Will be removed in 7.0")
   suspend fun registerTest(
      name: TestName,
      xmethod: TestXMethod,
      config: TestConfig?,
      test: suspend TestScope.() -> Unit,
   ) {
      registerTest(
         TestDefinitionBuilder.builder(name, TestType.Test)
            .withXmethod(xmethod)
            .withConfig(config)
            .build(test)
      )
   }

   /**
    * Includes the tests and extensions from the given [TestFactory] in this container.
    * Tests are registered in order as children of this container.
    *
    * This runs at execution time, when the spec has already started, so a factory that registers
    * spec level callbacks or extensions (a [BeforeSpecListener] or a [SpecExtension]) cannot be
    * included here: those would never run. Including such a factory throws [InvalidDslException].
    * Note that an `afterSpec` callback from the factory still runs, when the spec completes.
    */
   suspend fun include(factory: TestFactory) {
      factory.configuration.setParentConfiguration(testCase.spec)
      val neverRunExtensions = factory.extensions.filter { it is BeforeSpecListener || it is SpecExtension }
      if (neverRunExtensions.isNotEmpty()) {
         throw InvalidDslException(
            "Cannot include a factory that registers beforeSpec or a SpecExtension inside a container: " +
               "the spec has already started so these would never run. Include the factory at the root " +
               "of the spec instead, or register the spec level callbacks on the spec itself."
         )
      }
      // Spec construction is single threaded, but this method runs at execution time, where
      // sibling containers can execute concurrently (for example, under a concurrent
      // TestExecutionMode). The mutex keeps the read-filter-write cycle below atomic so
      // concurrently included factories cannot lose each other's extensions.
      testCase.spec.extensionsMutex.withLock {
         val existing = testCase.spec.extensions()
         val newExtensions = factory.extensions.filter { ext -> existing.none { it === ext } }
         if (newExtensions.isNotEmpty()) {
            testCase.spec.extensions(newExtensions)
         }
      }
      factory.tests.forEach { registerTest(it.copy(factoryId = factory.factoryId)) }
   }

   /**
    * Includes the tests and extensions from the given [TestFactory] in this container,
    * with the given [prefix] added to each of the factory's top-level test names.
    */
   suspend fun include(prefix: String, factory: TestFactory) {
      val renamed = factory.tests.map { test ->
         val name = test.name.copy(name = "$prefix ${test.name.name}")
         test.copy(name = name)
      }
      include(factory.copy(tests = renamed))
   }
}

@KotestTestScope
abstract class AbstractContainerScope(
   private val testScope: TestScope
) : ContainerScope {

   override val testCase: TestCase = testScope.testCase
   override val coroutineContext: CoroutineContext = testScope.coroutineContext

   private var _hasChildren = false

   @Deprecated("Use registerTest with TestDefinitionBuilder. Will be removed in 7.0")
   override suspend fun registerTestCase(nested: NestedTest) {
      _hasChildren = true
      @Suppress("DEPRECATION")
      testScope.registerTestCase(nested)
   }

   override suspend fun registerTest(test: TestDefinition) {
      _hasChildren = true
      testScope.registerTest(test)
   }

   override fun hasChildren(): Boolean = _hasChildren
}
