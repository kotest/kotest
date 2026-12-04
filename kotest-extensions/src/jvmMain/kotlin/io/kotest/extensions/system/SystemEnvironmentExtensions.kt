package io.kotest.extensions.system

import io.kotest.core.test.TestCase
import io.kotest.core.listeners.ProjectListener
import io.kotest.core.listeners.TestListener
import io.kotest.engine.test.TestResult
import io.kotest.extensions.system.OverrideMode.SetOrError
import java.lang.reflect.AccessibleObject
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Modifies System Environment with a chosen key and value
 *
 * This is a helper function for code that uses Environment Variables. It changes the specific [key] from [System.getenv]
 * with the specified [value], only during the execution of [block].
 *
 * To do this, this function uses a trick that makes the System Environment editable, and changes [key]. Any previous
 * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
 * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
 *
 * After the execution of [block], the environment is set to what it was before.
 *
 * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
 * already changed, the result is inconsistent, as the System Environment Map is a single map.
 */
inline fun <T> withEnvironment(key: String, value: String?, mode: OverrideMode = SetOrError, block: () -> T): T {
   return withEnvironment(key to value, mode, block)
}

/**
 * Modifies System Environment with a chosen key and value
 *
 * This is a helper function for code that uses Environment Variables. It changes the specific key from [System.getenv]
 * with the specified value, only during the execution of [block].
 *
 * To do this, this function uses a trick that makes the System Environment editable, and changes key. Any previous
 * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
 * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
 *
 * After the execution of [block], the environment is set to what it was before.
 *
 * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
 * already changed, the result is inconsistent, as the System Environment Map is a single map.
 */
inline fun <T> withEnvironment(environment: Pair<String, String?>, mode: OverrideMode = SetOrError, block: () -> T): T {
   return withEnvironment(mapOf(environment), mode, block)
}

/**
 * Modifies System Environment with chosen keys and values
 *
 * This is a helper function for code that uses Environment Variables. It changes the specific keys from [System.getenv]
 * with the specified values, only during the execution of [block].
 *
 * To do this, this function uses a trick that makes the System Environment editable, and changes key. Any previous
 * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
 * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
 *
 * After the execution of [block], the environment is set to what it was before.
 *
 * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
 * already changed, the result is inconsistent, as the System Environment Map is a single map.
 */
inline fun <T> withEnvironment(environment: Map<String, String?>, mode: OverrideMode = SetOrError, block: () -> T): T {
   val isWindows = "windows" in System.getProperty("os.name").orEmpty().lowercase()
   val originalEnvironment = if (isWindows) {
      System.getenv().toSortedMap(String.CASE_INSENSITIVE_ORDER)
   } else {
      System.getenv().toMap()
   }

   setEnvironmentMap(mode.override(originalEnvironment, environment))

   try {
      return block()
   } finally {
      setEnvironmentMap(originalEnvironment)
   }
}

@PublishedApi
// Implementation inspired from https://github.com/stefanbirkner/system-rule
internal fun setEnvironmentMap(map: Map<String, String?>) {
   val envMapOfVariables = getEditableMapOfVariables()
   val caseInsensitiveEnvironment = getCaseInsensitiveEnvironment()

   envMapOfVariables.clear()
   caseInsensitiveEnvironment?.clear()

   envMapOfVariables.putReplacingNulls(map)
   caseInsensitiveEnvironment?.putReplacingNulls(map)
}

@Suppress("UNCHECKED_CAST")
private fun getEditableMapOfVariables(): MutableMap<String, String> {
   val systemEnv = System.getenv()
   val classOfMap = systemEnv::class.java

   return classOfMap.getDeclaredField("m").asAccessible().get(systemEnv) as MutableMap<String, String>
}

@Suppress("UNCHECKED_CAST")
private fun getCaseInsensitiveEnvironment(): MutableMap<String, String>? {
   val processEnvironmentClass = Class.forName("java.lang.ProcessEnvironment")

   return try {
      processEnvironmentClass.getDeclaredField("theCaseInsensitiveEnvironment").asAccessible().get(null) as MutableMap<String, String>?
   } catch (_: NoSuchFieldException) {
      // Only available on Windows, OK to return null if it's not found
      null
   }
}

private fun Field.asAccessible(): Field {
   return apply {
      try {
         isAccessible = true
      } catch (e: RuntimeException) {
         // On Java 16 and later java.base does not open java.util and java.lang unless the JVM is started with
         // --add-opens: Burningwave Reflection, when it is in the class path, makes the field accessible instead.
         if (!BurningwaveReflection.setAccessible(this)) throw e
      }
   }
}

/**
 * Makes a member accessible through Burningwave Reflection (`org.burningwave:reflection`) when it is in the class
 * path together with ToolFactory JVM Driver (`io.github.toolfactory:jvm-driver`). Both are accessed through
 * reflection, so Kotest does not depend on them.
 */
private object BurningwaveReflection {
   private val facade: Any?
   private val setAccessible: Method?

   init {
      var instance: Any? = null
      var method: Method? = null
      try {
         val facadeClass = Class.forName(
            "org.burningwave.reflection.Facade", true, BurningwaveReflection::class.java.classLoader
         )
         val candidate = facadeClass.getField("INSTANCE").get(null)
         // the driver is null when ToolFactory JVM Driver is not available
         if (facadeClass.getMethod("getDriver").invoke(candidate) != null) {
            method = facadeClass.getMethod(
               "setAccessible", AccessibleObject::class.java, Boolean::class.javaPrimitiveType
            )
            instance = candidate
         }
      } catch (_: Throwable) {
         // Burningwave Reflection is not available
      }
      facade = instance
      setAccessible = method
   }

   fun setAccessible(member: AccessibleObject): Boolean {
      val target = facade ?: return false
      val method = setAccessible ?: return false
      return try {
         method.invoke(target, member, true)
         true
      } catch (_: Throwable) {
         false
      }
   }
}


abstract class SystemEnvironmentListener(private val environment: Map<String, String?>,
                                         private val mode: OverrideMode) {

   private val originalEnvironment = System.getenv().toMap()

   protected fun changeSystemEnvironment() {
      setEnvironmentMap(mode.override(originalEnvironment, environment))
   }

   protected fun resetSystemEnvironment() {
      setEnvironmentMap(originalEnvironment)
   }
}

/**
 * Modifies System Environment with chosen keys and values
 *
 * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
 * with the specified values, only during the execution of a test.
 *
 * To do this, this listener uses a trick that makes the System Environment editable, and changes the keys. Any previous
 * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
 * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
 *
 * After the execution of the test, the environment is set to what it was before.
 *
 * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
 * already changed, the result is inconsistent, as the System Environment Map is a single map.
 */
class SystemEnvironmentTestListener(environment: Map<String, String?>, mode: OverrideMode = SetOrError) :
   SystemEnvironmentListener(environment, mode), TestListener {

   /**
    * Modifies System Environment with chosen keys and values
    *
    * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
    * with the specified values, only during the execution of a test.
    *
    * To do this, this listener uses a trick that makes the System Environment editable and changes the keys. Any previous
    * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
    * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
    *
    * After the execution of the test, the environment is set to what it was before.
    *
    * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
    * already changed, the result is inconsistent, as the System Environment Map is a single map.
    */
   constructor(key: String, value: String?, mode: OverrideMode = SetOrError) : this(key to value, mode)

   /**
    * Modifies System Environment with chosen keys and values
    *
    * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
    * with the specified values, only during the execution of a test.
    *
    * To do this, this listener uses a trick that makes the System Environment editable and changes the keys. Any previous
    * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
    * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
    *
    * After the execution of the test, the environment is set to what it was before.
    *
    * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
    * already changed, the result is inconsistent, as the System Environment Map is a single map.
    */
   constructor(environment: Pair<String, String?>, mode: OverrideMode = SetOrError) : this(mapOf(environment), mode)

   override suspend fun beforeAny(testCase: TestCase) {
      changeSystemEnvironment()
   }

   override suspend fun afterAny(testCase: TestCase, result: TestResult) {
      resetSystemEnvironment()
   }
}

/**
 * Modifies System Environment with chosen keys and values
 *
 * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
 * with the specified values, during the execution of the project.
 *
 * To do this, this listener uses a trick that makes the System Environment editable and changes the keys. Any previous
 * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
 * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
 *
 * After the execution of the project, the environment is set to what it was before.
 *
 * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
 * already changed, the result is inconsistent, as the System Environment Map is a single map.
 */
class SystemEnvironmentProjectListener(environment: Map<String, String?>, mode: OverrideMode = SetOrError) :
   SystemEnvironmentListener(environment, mode), ProjectListener {


   /**
    * Modifies System Environment with chosen keys and values
    *
    * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
    * with the specified values, during the execution of the project.
    *
    * To do this, this listener uses a trick that makes the System Environment editable and changes the keys. Any previous
    * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
    * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
    *
    * After the execution of the project, the environment is set to what it was before.
    *
    * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
    * already changed, the result is inconsistent, as the System Environment Map is a single map.
    */
   constructor(key: String, value: String?, mode: OverrideMode = SetOrError) : this(key to value, mode)

   /**
    * Modifies System Environment with chosen keys and values
    *
    * This is a Listener for code that uses Environment Variables. It changes the specific keys from [System.getenv]
    * with the specified values, during the execution of the project.
    *
    * To do this, this listener uses a trick that makes the System Environment editable and changes the keys. Any previous
    * environment (anything not overridden) will also be in the environment. If the chosen key is in the environment,
    * it will be changed according to [mode]. If the chosen key is not in the environment, it will be included.
    *
    * After the execution of the project, the environment is set to what it was before.
    *
    * **ATTENTION**: This code is susceptible to race conditions. If you attempt to change the environment while it was
    * already changed, the result is inconsistent, as the System Environment Map is a single map.
    */
   constructor(environment: Pair<String, String?>, mode: OverrideMode = SetOrError) : this(mapOf(environment), mode)

   override suspend fun beforeProject() {
      changeSystemEnvironment()
   }

   override suspend fun afterProject() {
      resetSystemEnvironment()
   }
}
