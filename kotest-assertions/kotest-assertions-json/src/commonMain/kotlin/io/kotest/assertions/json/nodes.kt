package io.kotest.assertions.json

import kotlinx.serialization.Serializable

@Serializable
sealed class JsonNode {

   fun type() = when (this) {
      is ObjectNode -> "object"
      is ArrayNode -> "array"
      is BooleanNode -> "boolean"
      is StringNode -> "string"
      is NumberNode -> "number"
      NullNode -> "null"
   }

   data class ObjectNode(val elements: Map<String, JsonNode>) : JsonNode()

   data class ArrayNode(val elements: List<JsonNode>) : JsonNode()

   interface ValueNode

   data class BooleanNode(val value: Boolean) : JsonNode(), ValueNode

   data class StringNode(val value: String) : JsonNode(), ValueNode {

      companion object {

         private val numberRegex = """-?([1-9]\d*|0)(\.\d+)?([eE][+-]?\d+)?""".toRegex()
      }

      internal fun contentIsNumber() = value.matches(numberRegex)
      internal fun toNumberNode() = NumberNode(value)
   }

   data class NumberNode(val content: String) : JsonNode(), ValueNode {

      companion object {

         private val exponentRegex = """.+[eE][+-]?\d+""".toRegex()
      }

      fun lenientEquals(other: NumberNode): Boolean {

         if (other.content == content) return true

         exactNumberEquals(content, other.content)?.let { return it }

         val thisDouble = content.toDouble()
         val otherDouble = other.content.toDouble()
         if(
            (thisDouble == 0.0 || thisDouble == -0.0) &&
            (otherDouble == 0.0 || otherDouble == -0.0)
         ) return true

         // if one or the other uses exponent notation, we must compare by parsed value
         if (content.matches(exponentRegex) || other.content.matches(exponentRegex)) {
            return thisDouble == otherDouble
         }

         val fractionalZeroesRegex = """(\.\d*)0+$""".toRegex()
         /**
          * Removes insignificant part of a number. e.g. 1.0 -> 1 or 3.1400 -> 3.14
          */
         fun trimInsignificant(value: String): String =
            value.replace(fractionalZeroesRegex) { it.groupValues[1].trimEnd('0') }
               .trimEnd('.')

         return trimInsignificant(content) == trimInsignificant(other.content)

      }

   }

   object NullNode : JsonNode(), ValueNode
}

internal fun show(node: JsonNode): String {
   return when (node) {
      is JsonNode.ArrayNode -> "[${node.elements.joinToString(separator = ",") { show(it) }}]"
      is JsonNode.BooleanNode -> node.value.toString()
      JsonNode.NullNode -> "null"
      is JsonNode.NumberNode -> node.content
      is JsonNode.ObjectNode -> "{${node.elements.map { "\"${it.key}\": ${show(it.value)}" }.joinToString(separator = ",")}}"
      is JsonNode.StringNode -> node.value
   }
}

private val numberPartsRegex = """(-?)(\d+)(?:\.(\d+))?(?:[eE]([+-]?\d+))?""".toRegex()

/**
 * Compares two number literals by their exact decimal value, so `1E3`, `1000` and `1000.0` are equal while
 * `1e400` and `2e400` are not, although both become [Double.POSITIVE_INFINITY] when parsed to a [Double].
 * Returns null when either literal is not a plain decimal number.
 */
private fun exactNumberEquals(a: String, b: String): Boolean? {
   val x = normalizeNumber(a) ?: return null
   val y = normalizeNumber(b) ?: return null
   return x == y
}

/**
 * Normalizes a number literal to its sign, significant digits and exponent, e.g. `-1.50E2` to `-15e1`.
 */
private fun normalizeNumber(value: String): String? {
   val (sign, integer, fraction, exponent) = numberPartsRegex.matchEntire(value)?.destructured ?: return null
   val digits = (integer + fraction).trimStart('0')
   if (digits.isEmpty()) return "0"
   val significant = digits.trimEnd('0')
   val parsedExponent = exponent.ifEmpty { "0" }.toLongOrNull() ?: return null
   return "$sign${significant}e${parsedExponent - fraction.length + (digits.length - significant.length)}"
}
