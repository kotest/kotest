package io.kotest.extensions.spring

import io.kotest.common.ExperimentalKotest
import io.kotest.engine.test.CurrentTestCase
import org.springframework.beans.factory.config.BeanFactoryPostProcessor
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.core.task.TaskDecorator
import org.springframework.test.context.ContextConfigurationAttributes
import org.springframework.test.context.ContextCustomizer
import org.springframework.test.context.ContextCustomizerFactory
import org.springframework.test.context.MergedContextConfiguration
import org.springframework.test.context.TestContextManager
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask

/**
 * Loads the manager's application context, if it is not loaded yet, on a thread that belongs to no spec.
 *
 * Spring caches application contexts and shares them between every spec with the same configuration, so the threads a
 * context creates, such as an embedded server's or a scheduler's, are shared across specs. With
 * `outputCaptureSpecThreads` enabled, a thread belongs to the spec that was running where it was created, so those
 * threads, and their output, would otherwise belong to whichever spec happened to load the context first.
 */
internal fun TestContextManager.loadApplicationContextUnowned() {
   val testContext = testContext
   if (!testContext.hasApplicationContext()) runOnUnownedThread { testContext.applicationContext }
}

/**
 * Runs [block] on a new thread that belongs to no spec, waiting for it to finish, and rethrows what it throws.
 * Threads started from it belong to no spec either.
 */
@OptIn(ExperimentalKotest::class)
private fun <T> runOnUnownedThread(block: () -> T): T {
   val task = FutureTask(Callable(block))
   val thread = CurrentTestCase.unownedThreadFactory().newThread(task)
   thread.isDaemon = true
   thread.start()
   return try {
      task.get()
   } catch (e: ExecutionException) {
      throw e.cause ?: e
   }
}

/**
 * Adds a [TaskDecorator] that carries the current test onto tasks handed to Spring Boot's auto-configured task
 * executor, such as `@Async` methods, so their output is attributed to the test that submitted them and
 * [CurrentTestCase.get] returns that test.
 *
 * Registered in `META-INF/spring.factories`, so it applies to every Spring test context.
 */
internal class CurrentTestTaskDecoratorContextCustomizerFactory : ContextCustomizerFactory {
   override fun createContextCustomizer(
      testClass: Class<*>,
      configAttributes: MutableList<ContextConfigurationAttributes>,
   ): ContextCustomizer = CurrentTestTaskDecoratorContextCustomizer
}

/**
 * Registers [CurrentTestTaskDecorator] once the context's own bean definitions are known.
 *
 * Spring Boot 4 applies every [TaskDecorator] bean, combined, but earlier versions apply one only when it is the only
 * one, so adding ours next to an application's own would disable both. On those versions it is only added when the
 * application defines none.
 *
 * An object, so that every test context gets an equal customizer and Spring's context cache keeps sharing contexts.
 */
internal object CurrentTestTaskDecoratorContextCustomizer : ContextCustomizer {

   private const val BEAN_NAME = "kotestCurrentTestTaskDecorator"

   override fun customizeContext(context: ConfigurableApplicationContext, mergedConfig: MergedContextConfiguration) {
      // a plain BeanFactoryPostProcessor added here runs after the configuration classes have registered their beans
      context.addBeanFactoryPostProcessor(BeanFactoryPostProcessor { beanFactory ->
         val existing = beanFactory.getBeanNamesForType(TaskDecorator::class.java, true, false)
         if (existing.isEmpty() || combinesTaskDecorators()) {
            beanFactory.registerSingleton(BEAN_NAME, CurrentTestTaskDecorator)
         }
      })
   }

   private fun combinesTaskDecorators(): Boolean {
      val version = runCatching {
         Class.forName("org.springframework.boot.SpringBootVersion").getMethod("getVersion").invoke(null) as String?
      }.getOrNull()
      val major = version?.substringBefore('.')?.toIntOrNull() ?: return false
      return major >= 4
   }
}

/**
 * Runs each task with the test that submitted it as its current test. Tasks submitted outside a test are unchanged.
 */
internal object CurrentTestTaskDecorator : TaskDecorator {
   @OptIn(ExperimentalKotest::class)
   override fun decorate(runnable: Runnable): Runnable = CurrentTestCase.wrap(runnable)
}
