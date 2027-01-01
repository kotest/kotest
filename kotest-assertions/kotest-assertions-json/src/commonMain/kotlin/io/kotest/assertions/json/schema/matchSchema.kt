package io.kotest.assertions.json.schema

import io.kotest.assertions.json.ContainsSpec
import io.kotest.assertions.json.JsonNode
import io.kotest.assertions.json.toJsonTree
import io.kotest.common.ExperimentalKotest
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.and
import io.kotest.matchers.should
import io.kotest.matchers.shouldNot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

@ExperimentalKotest
infix fun String?.shouldMatchSchema(schema: JsonSchema) =
   this should stringJsonMatcher(schema)

@ExperimentalKotest
infix fun String?.shouldNotMatchSchema(schema: JsonSchema) =
   this shouldNot stringJsonMatcher(schema)

@ExperimentalKotest
internal fun stringJsonMatcher(schema: JsonSchema): Matcher<String?> {
   return parseToJson.and(matchSchema(schema).contramap { it?.let(Json::parseToJsonElement) })
}

@ExperimentalKotest
infix fun JsonElement.shouldMatchSchema(schema: JsonSchema) = this should matchSchema(schema)

@ExperimentalKotest
infix fun JsonElement.shouldNotMatchSchema(schema: JsonSchema) = this shouldNot matchSchema(schema)

val parseToJson = object : Matcher<String?> {
   override fun test(value: String?): MatcherResult {
      if (value == null) return MatcherResult(
         false,
         { "expected null to match schema: " },
         { "expected not to match schema, but null matched JsonNull schema" }
      )

      val parsed = runCatching {
         Json.parseToJsonElement(value)
      }

      return MatcherResult(
         parsed.isSuccess,
         { "Failed to parse actual as JSON: ${parsed.exceptionOrNull()?.message}" },
         { "Failed to parse actual as JSON: ${parsed.exceptionOrNull()?.message}" },
      )
   }
}

@ExperimentalKotest
fun matchSchema(schema: JsonSchema) = object : Matcher<JsonElement?> {
   override fun test(value: JsonElement?): MatcherResult {
      if (value == null) return MatcherResult(
         false,
         { "expected null to match schema: " },
         { "expected not to match schema, but null matched JsonNull schema" }
      )

      val tree = toJsonTree(value)
      val violations = validate("$", tree.root, schema.root)

      return MatcherResult(
         violations.isEmpty(),
         { violations.joinToString(separator = "\n") { "${it.path} => ${it.message}" } },
         { "Expected some violation against JSON schema, but everything matched" }
      )
   }
}

@ExperimentalKotest
private fun validate(
   currentPath: String,
   tree: JsonNode,
   expected: JsonSchemaElement,
): List<SchemaViolation> {
   fun propertyViolation(propertyName: String, message: String) =
      listOf(SchemaViolation("$currentPath.$propertyName", message))

   fun violation(message: String) =
      listOf(SchemaViolation(currentPath, message))

   fun violationIf(conditionResult: Boolean, message: String) = if (conditionResult) violation(message) else emptyList()

   fun <T> violation(matcher: Matcher<T>?, value: T) = matcher?.let {
      val matcherResult = it.test(value)
      violationIf(!matcherResult.passed(), matcherResult.failureMessage())
   } ?: emptyList()

   fun ContainsSpec.violation(tree: JsonNode.ArrayNode): List<SchemaViolation> {
      val schemaViolations = tree.elements.mapIndexed { i, node ->
         validate("\t$currentPath[$i]", node, schema)
      }
      return when (val foundElements = schemaViolations.count { it.isEmpty() }) {
         0 -> violation("Expected some item to match contains-specification:") + schemaViolations.flatten()
         !in minContains..maxContains -> violation("Expected items of type ${schema.typeName()} between $minContains and $maxContains, but found $foundElements")
         else -> emptyList()
      }

   }

   if (expected is JsonSchema.JsonEnum) {
      val matches = expected.values.any { enumValue ->
         when {
            enumValue == null -> tree is JsonNode.NullNode
            enumValue is String -> tree is JsonNode.StringNode && tree.value == enumValue
            enumValue is Boolean -> tree is JsonNode.BooleanNode && tree.value == enumValue
            // Integral enum values may arrive as any Kotlin integer type (e.g. an Int literal from the
            // DSL or a Long from schema parsing), so compare on the common Long representation.
            enumValue is Byte || enumValue is Short || enumValue is Int || enumValue is Long ->
               tree is JsonNode.NumberNode && tree.content.toLongOrNull() == (enumValue as Number).toLong()
            enumValue is Float || enumValue is Double ->
               tree is JsonNode.NumberNode && tree.content.toDoubleOrNull() == (enumValue as Number).toDouble()
            else -> false
         }
      }
      return if (matches) emptyList()
      else violation("Expected one of ${expected.values.joinToString(", ", "[", "]")} but was ${tree.type()}")
   }

   if (expected is JsonSchema.JsonAnyOf) {
      val results = expected.schemas.map { schema -> validate(currentPath, tree, schema) }
      return if (results.any { it.isEmpty() }) {
         emptyList()
      } else {
         val detail = expected.schemas.mapIndexed { i, schema ->
            "  ${schema.typeName()}: ${results[i].joinToString("; ") { "${it.path} => ${it.message}" }}"
         }.joinToString("\n")
         violation("Expected value to match anyOf(${expected.schemas.joinToString(", ") { it.typeName() }}), but none matched:\n$detail")
      }
   }

   if (expected is JsonSchema.JsonOneOf) {
      val results = expected.schemas.map { schema -> validate(currentPath, tree, schema) }
      val matchCount = results.count { it.isEmpty() }
      return when {
         matchCount == 1 -> emptyList()
         matchCount == 0 -> {
            val detail = expected.schemas.mapIndexed { i, schema ->
               "  ${schema.typeName()}: ${results[i].joinToString("; ") { "${it.path} => ${it.message}" }}"
            }.joinToString("\n")
            violation("Expected value to match oneOf(${expected.schemas.joinToString(", ") { it.typeName() }}), but none matched:\n$detail")
         }
         else -> {
            val matched = expected.schemas.filterIndexed { i, _ -> results[i].isEmpty() }
            violation("Expected value to match exactly one of oneOf(${expected.schemas.joinToString(", ") { it.typeName() }}), but $matchCount matched: ${matched.joinToString(", ") { it.typeName() }}")
         }
      }
   }

   return when (tree) {
      is JsonNode.ArrayNode -> {
         if (expected is JsonSchema.JsonArray) {
            val sizeViolation = violationIf(
               tree.elements.size < expected.minItems || tree.elements.size > expected.maxItems,
               "Expected items between ${expected.minItems} and ${expected.maxItems}, but was ${tree.elements.size}"
            )
            val matcherViolation = violation(expected.matcher, tree.elements.asSequence())
            val containsViolation = expected.contains?.violation(tree) ?: emptyList()
            val prefixItemsViolation = expected.prefixItems.flatMapIndexed { i, schema ->
               if (i < tree.elements.size) validate("$currentPath[$i]", tree.elements[i], schema)
               else emptyList()
            }
            val elementTypeViolation = expected.elementType?.let { schema ->
               val startIndex = expected.prefixItems.size
               tree.elements.drop(startIndex).flatMapIndexed { i, node ->
                  validate("$currentPath[${startIndex + i}]", node, schema)
               }
            } ?: emptyList()
            matcherViolation + sizeViolation + containsViolation + prefixItemsViolation + elementTypeViolation
         } else violation("Expected ${expected.typeName()}, but was array")
      }

      is JsonNode.ObjectNode -> {
         if (expected is JsonSchema.JsonObject) {
            val count = tree.elements.size
            val sizeViolation = when {
               count < expected.minProperties ->
                  violation("Expected property count to be at least ${expected.minProperties}, but was $count")
               expected.maxProperties != null && count > expected.maxProperties ->
                  violation("Expected property count to be at most ${expected.maxProperties}, but was $count")
               else -> emptyList()
            }
            val extraKeyViolations =
               if (!expected.additionalProperties)
                  tree.elements.keys
                     .filterNot { it in expected.properties.keys }
                     .flatMap {
                        propertyViolation(it, "Key undefined in schema, and schema is set to disallow extra keys")
                     }
               else emptyList()

            sizeViolation + extraKeyViolations + expected.properties.flatMap { (propertyName, schema) ->
               val actual = tree.elements[propertyName]

               if (actual == null) {
                  if (expected.requiredProperties.contains(propertyName)) {
                     propertyViolation(propertyName, "Expected ${schema.typeName()}, but was undefined")
                  } else {
                     emptyList()
                  }
               } else validate("$currentPath.$propertyName", actual, schema)
            }
         } else violation("Expected ${expected.typeName()}, but was object")
      }

      is JsonNode.NullNode -> {
         if (!isCompatible(tree, expected))
            violation("Expected ${expected.typeName()}, but was ${tree.type()}")
         else
            emptyList()
      }

      is JsonNode.NumberNode ->
         when (expected) {
            is JsonSchema.JsonInteger -> {
               val longValue = integerLongOrNull(tree.content)
               if (longValue == null) violation("Expected integer, but was number")
               else violation(expected.matcher, longValue)
            }

            is JsonSchema.JsonDecimal -> {
               violation(expected.matcher, tree.content.toDouble())
            }

            else -> violation("Expected ${expected.typeName()}, but was ${tree.type()}")
         }

      is JsonNode.StringNode ->
         if (expected is JsonSchema.JsonString) {
            violation(expected.matcher, tree.value)
         } else violation("Expected ${expected.typeName()}, but was ${tree.type()}")

      is JsonNode.BooleanNode ->
         if (expected is JsonSchema.JsonBoolean) {
            violation(expected.matcher, tree.value)
         }
         else if (!isCompatible(tree, expected))
            violation("Expected ${expected.typeName()}, but was ${tree.type()}")
         else emptyList()
   }
}

private class SchemaViolation(
   val path: String,
   message: String,
   cause: Throwable? = null
) : RuntimeException(message, cause)

private fun isCompatible(actual: JsonNode, schema: JsonSchemaElement) =
   (actual is JsonNode.BooleanNode && schema is JsonSchema.JsonBoolean) ||
      (actual is JsonNode.StringNode && schema is JsonSchema.JsonString) ||
      (actual is JsonNode.NumberNode && schema is JsonSchema.JsonNumber) ||
      (actual is JsonNode.NullNode && schema is JsonSchema.Null)

/**
 * Parses a JSON number with no fractional part into a [Long].
 * A JSON number is an integer when its fractional part is zero, so exponent
 * notation such as "1e5" is also an integer. Returns null when the value has a
 * fractional part or does not fit in a [Long].
 */
internal fun integerLongOrNull(content: String): Long? {
   content.toLongOrNull()?.let { return it }
   if (content.contains('.')) return null
   val asDouble = content.toDoubleOrNull() ?: return null
   if (asDouble % 1.0 != 0.0) return null
   // Strict bounds: values equal in magnitude to the boundaries (e.g.
   // -9223372036854775809) are rounded by the double conversion and cannot be
   // trusted to be exact; the exact Long.MIN_VALUE literal is handled above.
   return asDouble.takeIf { it > Long.MIN_VALUE.toDouble() && it < Long.MAX_VALUE.toDouble() }?.toLong()
}
