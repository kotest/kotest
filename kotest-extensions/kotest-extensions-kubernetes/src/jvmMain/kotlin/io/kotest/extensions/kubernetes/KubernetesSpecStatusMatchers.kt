package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.HasMetadata
import io.kotest.assertions.print.Printed
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Asserts that the resource spec satisfies the given [matcher].
 *
 * The spec is read from the resource's JavaBean `getSpec()` accessor, which all
 * fabric8 resource types with a spec expose. The resource type and the spec type
 * of the inner matcher are inferred at the call site:
 *
 * ```
 * pod should haveSpec(haveContainers("app"))
 * ```
 */
fun <T : HasMetadata, S> haveSpec(matcher: Matcher<S>): Matcher<T> =
   resourcePartMatcher("spec", "getSpec", matcher)

/**
 * Asserts that the resource status satisfies the given [matcher].
 *
 * The status is read from the resource's JavaBean `getStatus()` accessor, which all
 * fabric8 resource types with a status expose. The resource type and the status type
 * of the inner matcher are inferred at the call site:
 *
 * ```
 * pod should haveStatus(havePhase("Running"))
 * ```
 */
fun <T : HasMetadata, S> haveStatus(matcher: Matcher<S>): Matcher<T> =
   resourcePartMatcher("status", "getStatus", matcher)

private fun <T : HasMetadata, S> resourcePartMatcher(
   part: String,
   getter: String,
   matcher: Matcher<S>,
): Matcher<T> = object : Matcher<T> {
   override fun test(value: T): MatcherResult {
      val accessor = javaBeanAccessor(value.javaClass, getter)
      if (accessor == null) {
         return result(
            passed = false,
            expected = { Printed("$part to be present") },
            actual = { Printed(describe(value)) },
            failureMessage = { "${describe(value)} does not expose a $getter() accessor" },
            negatedFailureMessage = { "${describe(value)} exposes a $getter() accessor" },
         )
      }
      val raw = accessor.invoke(value)
      if (raw == null) {
         return result(
            passed = false,
            expected = { Printed("$part to be present") },
            actual = { Printed(describe(value)) },
            failureMessage = { "${describe(value)} has a null $part" },
            negatedFailureMessage = { "${describe(value)} has a null $part but should not" },
         )
      }
      @Suppress("UNCHECKED_CAST")
      val partValue = raw as S
      val inner = matcher.test(partValue)
      return if (inner.passed()) inner else result(
         passed = false,
         expected = { Printed(inner.failureMessage()) },
         actual = { Printed(describe(value)) },
         failureMessage = { "${describe(value)} $part should match the given matcher: ${inner.failureMessage()}" },
         negatedFailureMessage = { "${describe(value)} $part should not match the given matcher: ${inner.negatedFailureMessage()}" },
      )
   }
}

private val accessorCache = ConcurrentHashMap<String, Method?>()

private fun javaBeanAccessor(type: Class<*>, getter: String): Method? =
   accessorCache.computeIfAbsent("${type.name}.$getter") {
      type.methods.firstOrNull { it.name == getter && it.parameterCount == 0 && it.returnType != Void.TYPE }
   }
