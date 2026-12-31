package io.kotest.extensions.kubernetes

import com.fasterxml.jackson.core.type.TypeReference
import io.fabric8.kubernetes.api.model.HasMetadata
import io.fabric8.kubernetes.client.utils.Serialization
import io.kotest.assertions.print.Printed
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult

/**
 * A transformer applied to the serialized form of a resource before diffing,
 * allowing server-managed or otherwise irrelevant fields to be ignored.
 */
typealias ResourceTransformer = (Map<String, Any?>) -> Map<String, Any?>

/**
 * Default fields that Kubernetes servers generate and mutate, and that usually
 * carry no meaning when comparing an expected resource with its live counterpart.
 */
internal val generatedFieldPaths = setOf(
   "metadata.uid",
   "metadata.resourceVersion",
   "metadata.creationTimestamp",
   "metadata.deletionTimestamp",
   "metadata.generation",
   "metadata.managedFields",
)

/**
 * Asserts that the resource is structurally identical to [expected].
 *
 * Both resources are serialized and compared field by field; when the match fails,
 * the failure message reports only the paths that differ, for example:
 *
 * ```
 * ConfigMap 'app' should have no diff to the expected resource, but found differences:
 *  - data.key: expected two but was one
 *  - metadata.labels.team: expected core but was missing
 * ```
 *
 * Optional [transformers] are applied to both resources before comparing, which allows
 * generated fields such as uid, resourceVersion and timestamps to be ignored.
 * [ignoreGeneratedFields] and [ignoreStatus] are ready-made transformers.
 *
 * ```
 * client.resource(configMap).shouldEventually(haveNoDiffTo(expected, ignoreGeneratedFields()))
 * ```
 */
fun <T : HasMetadata> haveNoDiffTo(
   expected: T,
   vararg transformers: ResourceTransformer,
): Matcher<T> = object : Matcher<T> {
   override fun test(value: T): MatcherResult {
      val differences = diff(
         applyTransformers(value, transformers),
         applyTransformers(expected, transformers),
      )
      return result(
         passed = differences.isEmpty(),
         expected = { Printed("no differences with ${describe(expected)}") },
         actual = { Printed(describe(value)) },
         failureMessage = {
            "${describe(value)} should have no diff to ${describe(expected)}, but found differences:\n" +
               differences.joinToString(separator = "\n") { " - $it" }
         },
         negatedFailureMessage = {
            "${describe(value)} should differ from ${describe(expected)}, but no differences were found"
         },
      )
   }
}

private fun applyTransformers(resource: HasMetadata, transformers: Array<out ResourceTransformer>): Map<String, Any?> {
   val map = toMap(resource)
   return transformers.fold(map) { acc, transformer -> transformer(acc) }
}

/**
 * A transformer that removes the given dot separated [paths] from the resource map,
 * for example `ignore("metadata.labels.internal", "status")`.
 */
fun ignore(vararg paths: String): ResourceTransformer = { map ->
   paths.fold(map) { acc, path -> removePath(acc, path.split('.')) }
}

/**
 * A transformer that removes the fields Kubernetes servers generate and mutate:
 * uid, resourceVersion, creationTimestamp, deletionTimestamp, generation and managedFields.
 */
fun ignoreGeneratedFields(): ResourceTransformer = ignore(*generatedFieldPaths.toTypedArray())

/**
 * A transformer that removes the entire status of the resource.
 */
fun ignoreStatus(): ResourceTransformer = ignore("status")

private fun removePath(map: Map<String, Any?>, path: List<String>): Map<String, Any?> {
   if (path.isEmpty()) return map
   val head = path.first()
   val tail = path.drop(1)
   if (!map.containsKey(head)) return map
   if (tail.isEmpty()) {
      return map.toMutableMap().apply { remove(head) }
   }
   val child = map[head]
   if (child !is Map<*, *>) return map
   @Suppress("UNCHECKED_CAST")
   val childMap = child as Map<String, Any?>
   return map.toMutableMap().apply { put(head, removePath(childMap, tail)) }
}

internal fun toMap(resource: HasMetadata): Map<String, Any?> =
   Serialization.jsonMapper()
      .readValue(Serialization.asJson(resource), object : TypeReference<Map<String, Any?>>() {})

internal fun diff(actual: Map<String, Any?>, expected: Map<String, Any?>, path: String = ""): List<String> {
   val differences = mutableListOf<String>()
   val keys = (actual.keys + expected.keys).distinct().sorted()
   for (key in keys) {
      val currentPath = if (path.isEmpty()) key else "$path.$key"
      val actualValue = actual[key]
      val expectedValue = expected[key]
      if (actualValue is Map<*, *> && expectedValue is Map<*, *>) {
         @Suppress("UNCHECKED_CAST")
         differences += diff(actualValue as Map<String, Any?>, expectedValue as Map<String, Any?>, currentPath)
      } else if (actualValue is List<*> && expectedValue is List<*>) {
         differences += diffLists(actualValue, expectedValue, currentPath)
      } else if (actualValue != expectedValue) {
         differences += when {
            expectedValue == null -> "$currentPath: expected to be missing but was ${render(actualValue)}"
            actualValue == null -> "$currentPath: expected ${render(expectedValue)} but was missing"
            else -> "$currentPath: expected ${render(expectedValue)} but was ${render(actualValue)}"
         }
      }
   }
   return differences
}

private fun diffLists(actual: List<*>, expected: List<*>, path: String): List<String> {
   val differences = mutableListOf<String>()
   val maxSize = maxOf(actual.size, expected.size)
   for (index in 0 until maxSize) {
      val currentPath = "$path[$index]"
      val actualValue = actual.getOrNull(index)
      val expectedValue = expected.getOrNull(index)
      if (actualValue is Map<*, *> && expectedValue is Map<*, *>) {
         @Suppress("UNCHECKED_CAST")
         differences += diff(actualValue as Map<String, Any?>, expectedValue as Map<String, Any?>, currentPath)
      } else if (actualValue is List<*> && expectedValue is List<*>) {
         differences += diffLists(actualValue, expectedValue, currentPath)
      } else if (actualValue != expectedValue) {
         differences += when {
            expectedValue == null -> "$currentPath: expected to be missing but was ${render(actualValue)}"
            actualValue == null -> "$currentPath: expected ${render(expectedValue)} but was missing"
            else -> "$currentPath: expected ${render(expectedValue)} but was ${render(actualValue)}"
         }
      }
   }
   return differences
}

private fun render(value: Any?): String = when (value) {
   is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}") { "${it.key}=${it.value}" }
   is List<*> -> value.joinToString(prefix = "[", postfix = "]") { render(it) }
   else -> value.toString()
}
