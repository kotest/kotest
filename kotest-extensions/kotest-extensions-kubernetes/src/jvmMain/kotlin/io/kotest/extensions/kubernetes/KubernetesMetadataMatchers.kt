package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.HasMetadata
import io.fabric8.kubernetes.api.model.ObjectMeta
import io.fabric8.kubernetes.api.model.OwnerReference
import io.kotest.assertions.print.Printed
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.MatcherResultBuilder

/**
 * Asserts that the metadata has the given name.
 *
 * ```
 * configMap.metadata should haveName("app")
 * ```
 */
fun haveName(name: String): Matcher<ObjectMeta> = object : Matcher<ObjectMeta> {
   override fun test(value: ObjectMeta): MatcherResult = result(
      passed = value.name == name,
      expected = { Printed(name) },
      actual = { Printed(value.name) },
      failureMessage = { "metadata.name should be '$name' but was '${value.name ?: "<null>"}'" },
      negatedFailureMessage = { "metadata.name should not be '$name'" },
   )
}

/**
 * Asserts that the metadata has the given namespace.
 *
 * ```
 * configMap.metadata should haveNamespace("default")
 * ```
 */
fun haveNamespace(namespace: String): Matcher<ObjectMeta> = object : Matcher<ObjectMeta> {
   override fun test(value: ObjectMeta): MatcherResult = result(
      passed = value.namespace == namespace,
      expected = { Printed(namespace) },
      actual = { Printed(value.namespace) },
      failureMessage = { "metadata.namespace should be '$namespace' but was '${value.namespace ?: "<null>"}'" },
      negatedFailureMessage = { "metadata.namespace should not be '$namespace'" },
   )
}

/**
 * Asserts that the metadata has the given namespaced name, in the format "namespace/name".
 *
 * ```
 * configMap.metadata should haveNamespacedName("default/app")
 * ```
 */
fun haveNamespacedName(namespacedName: String): Matcher<ObjectMeta> {
   val parts = namespacedName.split('/', limit = 2)
   require(parts.size == 2) { "namespacedName must be in the format 'namespace/name' but was '$namespacedName'" }
   val (namespace, name) = parts
   return object : Matcher<ObjectMeta> {
      override fun test(value: ObjectMeta): MatcherResult = result(
         passed = value.namespace == namespace && value.name == name,
         expected = { Printed(namespacedName) },
         actual = { Printed(value.namespace?.let { ns -> value.name?.let { n -> "$ns/$n" } } ?: "<null>") },
         failureMessage = { "metadata should have namespaced name '$namespacedName' but was '${value.namespace ?: "<null>"}/${value.name ?: "<null>"}'" },
         negatedFailureMessage = { "metadata should not have namespaced name '$namespacedName'" },
      )
   }
}

/**
 * Asserts that the metadata contains all the given [expected] owner references,
 * comparing full [OwnerReference] values. Additional owner references are allowed.
 *
 * ```
 * configMap.metadata should haveOwnerReferences(ownerReference)
 * ```
 */
fun haveOwnerReferences(vararg expected: OwnerReference): Matcher<ObjectMeta> {
   require(expected.isNotEmpty()) { "At least one owner reference must be provided" }
   return object : Matcher<ObjectMeta> {
      override fun test(value: ObjectMeta): MatcherResult {
         val actual = value.ownerReferences.orEmpty()
         val missing = expected.filterNot { expectedRef -> actual.any { it == expectedRef } }
         return result(
            passed = missing.isEmpty(),
            expected = { Printed(expected.joinToString(prefix = "[", postfix = "]") { it.uid }) },
            actual = { Printed(actual.joinToString(prefix = "[", postfix = "]") { it.uid }) },
            failureMessage = {
               "metadata should contain owner references [${expected.joinToString { it.uid }}] " +
                  "but was missing [${missing.joinToString { it.uid }}]"
            },
            negatedFailureMessage = {
               "metadata should not contain owner references [${expected.joinToString { it.uid }}]"
            },
         )
      }
   }
}

/**
 * Asserts that the resource metadata satisfies the given [matcher]:
 *
 * ```
 * configMap should haveMetadata(haveName("app"))
 * ```
 */
fun <T : HasMetadata> haveMetadata(matcher: Matcher<ObjectMeta>): Matcher<T> = object : Matcher<T> {
   override fun test(value: T): MatcherResult {
      val meta = value.metadata
      if (meta == null) return nullMetadataResult(value)
      val inner = matcher.test(meta)
      return if (inner.passed()) inner else result(
         passed = false,
         expected = { Printed(inner.failureMessage()) },
         actual = { Printed(describe(value)) },
         failureMessage = { "${describe(value)} metadata should match the given matcher: ${inner.failureMessage()}" },
         negatedFailureMessage = { "${describe(value)} metadata should not match the given matcher: ${inner.negatedFailureMessage()}" },
      )
   }
}

/**
 * Asserts that the resource metadata satisfies the given [block], which runs
 * assertions against the [ObjectMeta] receiver:
 *
 * ```
 * configMap should haveMetadata {
 *    name shouldBe "app"
 *    labels should containKey("team")
 * }
 * ```
 */
fun <T : HasMetadata> haveMetadata(block: ObjectMeta.() -> Unit): Matcher<T> = object : Matcher<T> {
   override fun test(value: T): MatcherResult {
      val meta = value.metadata
      if (meta == null) return nullMetadataResult(value)
      return try {
         meta.block()
         result(
            passed = true,
            expected = { Printed("metadata to satisfy the given block") },
            actual = { Printed(describe(value)) },
            failureMessage = { "metadata should satisfy the given block" },
            negatedFailureMessage = { "metadata should not satisfy the given block" },
         )
      } catch (e: AssertionError) {
         result(
            passed = false,
            expected = { Printed("metadata to satisfy the given block") },
            actual = { Printed(describe(value)) },
            failureMessage = { "${describe(value)} metadata did not satisfy the given block: ${e.message}" },
            negatedFailureMessage = { "${describe(value)} metadata satisfied the given block but should not have" },
         )
      }
   }
}

private fun nullMetadataResult(value: HasMetadata): MatcherResult = result(
   passed = false,
   expected = { Printed("resource to have metadata") },
   actual = { Printed(describe(value)) },
   failureMessage = { "${describe(value)} has no metadata" },
   negatedFailureMessage = { "${describe(value)} has metadata" },
)

internal fun describe(value: HasMetadata): String {
   val name = value.metadata?.name
   val namespace = value.metadata?.namespace
   return buildString {
      append(value.kind ?: value.javaClass.simpleName)
      if (namespace != null) append(" '$namespace/$name'")
      else if (name != null) append(" '$name'")
   }
}

internal fun result(
   passed: Boolean,
   expected: () -> Printed,
   actual: () -> Printed,
   failureMessage: () -> String,
   negatedFailureMessage: () -> String,
): MatcherResult = MatcherResultBuilder
   .create(passed)
   .withFailureMessage(failureMessage)
   .withNegatedFailureMessage(negatedFailureMessage)
   .withValues(expected, actual)
   .build()
