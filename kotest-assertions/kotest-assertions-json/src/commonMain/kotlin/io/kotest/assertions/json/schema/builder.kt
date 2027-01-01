@file:Suppress("unused") // We use unused receivers to scope DSL functions

package io.kotest.assertions.json.schema

import io.kotest.assertions.json.ContainsSpec
import io.kotest.assertions.json.JsonNode
import io.kotest.common.ExperimentalKotest
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@DslMarker
annotation class JsonSchemaMarker

@JsonSchemaMarker
@ExperimentalKotest
@Serializable(with = SchemaDeserializer::class)
sealed interface JsonSchemaElement {
   fun typeName(): String
}

internal interface ValueNode<T> {
   val matcher: Matcher<T>?
      get() = null
}

@ExperimentalKotest
data class JsonSchema(
   val root: JsonSchemaElement
) {

   /**
    * Provides a way to access pre-defined schemas in a conventional way (e.g. `type()`). Example:
    * ```kotlin
    * val addressSchema = jsonSchema {
    *   obj {
    *     withProperty("street") { string() }
    *     withProperty("zipCode") { integer { beEven() } }
    *   }
    * }
    *
    * val personSchema = jsonSchema {
    *   obj {
    *     withProperty("name") { string() }
    *     withProperty("address") { addressSchema() }
    *   }
    * }
    * ```
    */
   @ExperimentalKotest
   operator fun invoke() = root

   object Builder
   internal interface JsonNumber

   data class JsonArray(
     val minItems: Int = 0,
     val maxItems: Int = Int.MAX_VALUE,
     val matcher: Matcher<Sequence<JsonNode>>? = null,
     val contains: ContainsSpec? = null,
     val elementType: JsonSchemaElement? = null,
     val prefixItems: List<JsonSchemaElement> = emptyList(),
   ) : JsonSchemaElement {
      override fun typeName() = "array"
   }

   /**
    * Represents an enum schema element that constrains a value to a fixed set of allowed values.
    * Allowed values can be strings, numbers, booleans, or null.
    *
    * https://json-schema.org/understanding-json-schema/reference/enum.html
    */
   data class JsonEnum(val values: List<Any?>) : JsonSchemaElement {
      override fun typeName() = "enum"
   }

   class JsonObjectBuilder {
      var additionalProperties: Boolean = true
      var minProperties: Int = 0
      var maxProperties: Int? = null
      var properties: MutableMap<String, JsonSchemaElement> = mutableMapOf()

      /**
       * https://json-schema.org/understanding-json-schema/reference/object.html#required-properties
       */
      var requiredProperties: MutableList<String> = mutableListOf()

      /**
       * By default, properties are optional.
       * Using [requiredProperties], you can specify that it must be included.
       */
      fun withProperty(
         name: String,
         optional: Boolean = false,
         elementBuilder: Builder.() -> JsonSchemaElement
      ) {
         properties[name] = Builder.elementBuilder()
         if (!optional) requiredProperties.add(name)
      }

      fun string(
         name: String,
         optional: Boolean = false,
         matcherBuilder: () -> Matcher<String>? = { null }
      ) = withProperty(name, optional) { string(matcherBuilder) }

      fun integer(
         name: String,
         optional: Boolean = false,
         matcherBuilder: () -> Matcher<Long>? = { null }
      ) = withProperty(name, optional) { integer(matcherBuilder) }

      fun decimal(
         name: String,
         optional: Boolean = false,
         matcherBuilder: () -> Matcher<Double>? = { null }
      ) = withProperty(name, optional) { decimal(matcherBuilder) }

      fun number(
         name: String,
         optional: Boolean = false,
         matcherBuilder: () -> Matcher<Double>? = { null }
      ) = withProperty(name, optional) { number(matcherBuilder) }

      fun array(
         name: String,
         optional: Boolean = false,
         typeBuilder: () -> JsonSchemaElement
      ) = withProperty(name, optional) { array(typeBuilder = typeBuilder) }

      fun obj(
         name: String,
         optional: Boolean = false,
         dsl: JsonSchema.JsonObjectBuilder.() -> Unit = {}
      ) = withProperty(name, optional) { obj(dsl) }

      fun boolean(
         name: String,
         optional: Boolean = false,
         matcherBuilder: () -> Matcher<Boolean>? = { null }
      ) = withProperty(name, optional) { boolean(matcherBuilder) }

      fun `null`(
         name: String,
         optional: Boolean = false,
      ) = withProperty(name, optional) { `null`() }

      fun build() = JsonObject(
         additionalProperties = additionalProperties,
         minProperties = minProperties,
         maxProperties = maxProperties,
         properties = properties,
         requiredProperties = requiredProperties
      )
   }

   @Serializable
   data class JsonObject(
      /**
       * Controls whether this node allows additional properties to be defined or not.
       * By default, additional properties are _allowed_
       *
       * https://json-schema.org/understanding-json-schema/reference/object.html#additional-properties
       */
      val additionalProperties: Boolean = true,
      val minProperties: Int = 0,
      val maxProperties: Int? = null,
      val properties: Map<String, JsonSchemaElement>,

      /**
       * https://json-schema.org/understanding-json-schema/reference/object.html#required-properties
       *
       * The JSON Schema keyword for this is `required`. [JsonNames] lets [parseSchema] accept that
       * standard spelling, while keeping the DSL's `requiredProperties` name working for schemas
       * already written with it.
       */
      @OptIn(ExperimentalSerializationApi::class)
      @JsonNames("required")
      val requiredProperties: List<String> = emptyList(),
   ) : JsonSchemaElement {
      operator fun get(name: String): JsonSchemaElement? = properties[name]
      override fun typeName() = "object"
   }

   data class JsonString(override val matcher: Matcher<String>? = null) : JsonSchemaElement, ValueNode<String> {
      override fun typeName() = "string"
   }

   data class JsonInteger(
      override val matcher: Matcher<Long>? = null
   ) : JsonSchemaElement, JsonNumber, ValueNode<Long> {
      override fun typeName() = "integer"
   }

   data class JsonDecimal(
      override val matcher: Matcher<Double>? = null
   ) : JsonSchemaElement, JsonNumber, ValueNode<Double> {
      override fun typeName() = "number"
   }

   @Serializable
   data class JsonBoolean(
      override val matcher: Matcher<Boolean>? = null
   ) : JsonSchemaElement, ValueNode<Boolean> {
      override fun typeName() = "boolean"
   }

   @Serializable
   object Null : JsonSchemaElement {
      override fun typeName() = "null"
   }

   /**
    * Represents a composite schema that passes validation if **any** of the given [schemas] match.
    *
    * https://json-schema.org/understanding-json-schema/reference/combining.html#anyof
    */
   data class JsonAnyOf(val schemas: List<JsonSchemaElement>) : JsonSchemaElement {
      override fun typeName() = "anyOf(${schemas.joinToString(", ") { it.typeName() }})"
   }

   /**
    * Represents a composite schema that passes validation if **exactly one** of the given [schemas] matches.
    *
    * https://json-schema.org/understanding-json-schema/reference/combining.html#oneof
    */
   data class JsonOneOf(val schemas: List<JsonSchemaElement>) : JsonSchemaElement {
      override fun typeName() = "oneOf(${schemas.joinToString(", ") { it.typeName() }})"
   }
}


/**
 * Creates a [JsonSchema.JsonString] node, which is a leaf node that will hold a [String] value.
 * Optionally, you can provide a [matcherBuilder] that constructs a [io.kotest.matchers.Matcher] which the node will be tested with.
 */
@ExperimentalKotest
fun JsonSchema.Builder.string(matcherBuilder: () -> Matcher<String>? = { null }) =
   JsonSchema.JsonString(matcherBuilder())

/**
 * Creates a [JsonSchema.JsonInteger] node, which is a leaf node that will hold a [Long] value.
 * Optionally, you can provide a [matcherBuilder] that constructs a [io.kotest.matchers.Matcher] which the node will be tested with.
 */
@ExperimentalKotest
fun JsonSchema.Builder.integer(matcherBuilder: () -> Matcher<Long>? = { null }) =
   JsonSchema.JsonInteger(matcherBuilder())

/**
 * Creates a [JsonSchema.JsonDecimal] node, which is a leaf node that will hold a [Double] value.
 * Optionally, you can provide a [matcherBuilder] that constructs a [io.kotest.matchers.Matcher] which the node will be tested with.
 */
@ExperimentalKotest
fun JsonSchema.Builder.number(matcherBuilder: () -> Matcher<Double>? = { null }) =
   JsonSchema.JsonDecimal(matcherBuilder())

/**
 * Alias for [number]
 *
 * Creates a [JsonSchema.JsonDecimal] node, which is a leaf node that will hold a [Double] value.
 * Optionally, you can provide a [matcherBuilder] that constructs a [io.kotest.matchers.Matcher] which the node will be tested with.
 */
@ExperimentalKotest
fun JsonSchema.Builder.decimal(matcherBuilder: () -> Matcher<Double>? = { null }) =
   JsonSchema.JsonDecimal(matcherBuilder())

/**
 * Creates a [JsonSchema.JsonBoolean] node, which is a leaf node that will hold a [Boolean] value.
 * It supports no further configuration. The actual value must always be either true or false.
 */
@ExperimentalKotest
fun JsonSchema.Builder.boolean(matcherBuilder: () -> Matcher<Boolean>? = { null })  = JsonSchema.JsonBoolean(matcherBuilder())

/**
 * Creates a [JsonSchema.Null] node, which is a leaf node that must always be null, if present.
 */
@ExperimentalKotest
fun JsonSchema.Builder.`null`() = JsonSchema.Null

/**
 * Creates a [JsonSchema.JsonObject] node. Expand on the object configuration using the [dsl] which lets you specify
 * properties using [JsonSchema.JsonObjectBuilder.withProperty]
 *
 * Example:
 * ```kotlin
 * val personSchema = jsonSchema {
 *   obj {
 *     withProperty("name") { string() }
 *     withProperty("age") { number() }
 *   }
 * }
 * ```
 */
@ExperimentalKotest
fun JsonSchema.Builder.obj(dsl: JsonSchema.JsonObjectBuilder.() -> Unit = {}) =
   JsonSchema.JsonObjectBuilder().apply(dsl).build()

/**
 * Defines a [JsonSchema.JsonArray] node where the elements are of the type provided by [typeBuilder].
 * The length of the array can be specified using the [minItems] and [maxItems] keywords. Schema can ensure
 * that each of item in an array is unique specified by [uniqueItems] keyword.
 *
 * Use [prefixItems] to define tuple validation, where each position in the array is validated against
 * a specific schema. If [typeBuilder] is also specified, it acts as the schema for any items beyond
 * the prefix.
 *
 * @param minItems - minimum array length, default value is 0
 * @param maxItems - maximum array length, default value is [Int.MAX_VALUE]
 * @param uniqueItems - item uniqueness, default value is false
 * @param prefixItems - schemas for specific array positions (tuple validation)
 */
@ExperimentalKotest
fun JsonSchema.Builder.array(
   minItems: Int = 0,
   maxItems: Int = Int.MAX_VALUE,
   uniqueItems: Boolean = false,
   contains: ContainsSpec? = null,
   prefixItems: List<JsonSchemaElement> = emptyList(),
   typeBuilder: (() -> JsonSchemaElement?)? = null
): JsonSchema.JsonArray {
   val matcher: Matcher<Sequence<JsonNode>>? = if (uniqueItems) beUniqueJsonNodes() else null
   return JsonSchema.JsonArray(minItems, maxItems, matcher, contains, typeBuilder?.invoke(), prefixItems)
}

/**
 * A matcher that fails when a sequence of [JsonNode]s contains duplicates under JSON equality:
 * JSON Schema considers two numbers equal when they are numerically equal, so `[1, 1.0]`,
 * `[0, -0]` and `[1e3, 1000]` are not unique, while a number and its string form are distinct.
 */
internal fun beUniqueJsonNodes(): Matcher<Sequence<JsonNode>> = object : Matcher<Sequence<JsonNode>> {
   override fun test(value: Sequence<JsonNode>): MatcherResult {
      val groups = mutableListOf<Pair<JsonNode, MutableList<Int>>>()
      value.forEachIndexed { index, node ->
         val group = groups.firstOrNull { (representative, _) -> jsonEquals(representative, node) }
         if (group == null) groups.add(node to mutableListOf(index))
         else group.second.add(index)
      }
      val duplicates = groups.filter { (_, indexes) -> indexes.size > 1 }
      return MatcherResult(
         duplicates.isEmpty(),
         { "Sequence should be unique, but has:\n${duplicates.joinToString(separator = "\n") { (node, indexes) -> "$node at indexes: $indexes" }}" },
         { "Sequence should contain duplicates, but all elements are unique" }
      )
   }
}

private fun jsonEquals(a: JsonNode, b: JsonNode): Boolean = when {
   a is JsonNode.NumberNode && b is JsonNode.NumberNode -> a.lenientEquals(b)
   a is JsonNode.ObjectNode && b is JsonNode.ObjectNode ->
      a.elements.keys == b.elements.keys &&
         a.elements.all { (name, value) -> b.elements[name]?.let { jsonEquals(value, it) } == true }
   a is JsonNode.ArrayNode && b is JsonNode.ArrayNode ->
      a.elements.size == b.elements.size && a.elements.zip(b.elements).all { (x, y) -> jsonEquals(x, y) }
   else -> a == b
}

/**
 * Creates a [JsonSchema.JsonEnum] node that constrains a value to one of the given [values].
 * Allowed values can be strings, numbers (Long or Double), booleans, or null.
 *
 * Example:
 * ```kotlin
 * val streetTypeSchema = jsonSchema { enum("Avenue", "Street", "Boulevard") }
 * ```
 *
 * https://json-schema.org/understanding-json-schema/reference/enum.html
 */
@ExperimentalKotest
fun JsonSchema.Builder.enum(vararg values: Any?) = JsonSchema.JsonEnum(values.toList())

@ExperimentalKotest
fun jsonSchema(
   rootBuilder: JsonSchema.Builder.() -> JsonSchemaElement
): JsonSchema = JsonSchema(
   JsonSchema.Builder.rootBuilder()
)

/**
 * Creates a [JsonSchema.JsonAnyOf] node that passes validation when **any** of the given [schemas] match.
 *
 * Example:
 * ```kotlin
 * val schema = jsonSchema { anyOf(string(), integer()) }
 * ```
 *
 * https://json-schema.org/understanding-json-schema/reference/combining.html#anyof
 */
@ExperimentalKotest
fun JsonSchema.Builder.anyOf(vararg schemas: JsonSchemaElement): JsonSchema.JsonAnyOf {
   require(schemas.isNotEmpty()) { "anyOf requires at least one schema" }
   return JsonSchema.JsonAnyOf(schemas.toList())
}

/**
 * Creates a [JsonSchema.JsonOneOf] node that passes validation when **exactly one** of the given [schemas] matches.
 *
 * Example:
 * ```kotlin
 * val schema = jsonSchema { oneOf(string(), integer()) }
 * ```
 *
 * https://json-schema.org/understanding-json-schema/reference/combining.html#oneof
 */
@ExperimentalKotest
fun JsonSchema.Builder.oneOf(vararg schemas: JsonSchemaElement): JsonSchema.JsonOneOf {
   require(schemas.isNotEmpty()) { "oneOf requires at least one schema" }
   return JsonSchema.JsonOneOf(schemas.toList())
}

/**
 * Builds a [ContainsSpec] for the [JsonSchema.Builder.array] `contains` keyword.
 *
 * As in the JSON Schema spec, [minContains] defaults to 1: without it, at least one item must match
 * the contains schema. A value of 0 makes `contains` pass even when no item matches.
 *
 * https://json-schema.org/understanding-json-schema/reference/array.html#contains
 */
fun JsonSchema.Builder.containsSpec(
   minContains: Int = 1,
   maxContains: Int = Int.MAX_VALUE,
   schema: JsonSchema.Builder.() -> JsonSchemaElement
) = ContainsSpec(schema(), minContains = minContains, maxContains = maxContains)
