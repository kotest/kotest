package io.kotest.assertions.json

import com.jayway.jsonpath.InvalidPathException
import com.jayway.jsonpath.JsonPath
import com.jayway.jsonpath.PathNotFoundException
import com.jayway.jsonpath.spi.mapper.MappingException
import io.kotest.assertions.json.ExtractValueOutcome.ExtractedValue
import io.kotest.assertions.json.ExtractValueOutcome.JsonPathNotFound
import io.kotest.assertions.print.print
import io.kotest.common.KotestInternal
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.MatcherResultBuilder
import io.kotest.matchers.should
import io.kotest.matchers.shouldNot
import org.intellij.lang.annotations.Language
import kotlin.contracts.contract

inline fun <reified T> String?.shouldContainJsonKeyValue(@Language("JSONPath") path: String, value: T) {
   contract {
      returns() implies (this@shouldContainJsonKeyValue != null)
   }

   this should containJsonKeyValue(path, value)
}

inline fun <reified T> String.shouldNotContainJsonKeyValue(@Language("JSONPath") path: String, value: T) =
   this shouldNot containJsonKeyValue(path, value)

inline fun <reified T> containJsonKeyValue(@Language("JSONPath") path: String, t: T) =
   containJsonKeyValue(path, t, clazz<T>(t))

inline fun <reified T> clazz(t: T?) = t?.let {
   when {
      t is Collection<*> -> List::class.java
      t is Map<*, *> -> Map::class.java
   else -> it::class.java
} } ?: Nothing::class.java

@KotestInternal
fun <T, C: Class<out T>> containJsonKeyValue(path: String, t: T, tClass: C) = object : Matcher<String?> {
   private fun keyIsAbsentFailure(validSubPathDescription: String) = MatcherResult(
      false,
      { "Expected given to contain json key <'$path'> but key was not found. $validSubPathDescription" },
      { "Expected given to not contain json key <'$path'> but key was found." }
   )

   private fun invalidJsonFailure(actualJson: String?) = MatcherResult(
      false,
      { "Expected a valid JSON, but was ${if (actualJson == null) "null" else "empty" }" },
      { "Expected a valid JSON, but was ${if (actualJson == null) "null" else "empty" }" },
   )

   override fun test(value: String?): MatcherResult {
      if (value.isNullOrEmpty()) return invalidJsonFailure(value)

      val sub =
         if (value.length < 50) value.trim()
         else value.substring(0, 50).trim() + "..."

      when(val actualKeyValue = extractByPath(json = value, path = path, tClass)) {
          is ExtractedValue<*> -> {
             val actualValue = actualKeyValue.value
             val passed = t == actualValue
             return MatcherResultBuilder.create(passed)
                .withValues(expected = { t.print() }, actual = { actualValue.print() })
                .withFailureMessage { "Value mismatch at '$path'" }
                .withNegatedFailureMessage { "$sub should not contain the element $path = $t" }
                .build()
          }
          is JsonPathNotFound -> {
             val subPathDescription = findValidSubPath(value, path).description()
             return keyIsAbsentFailure(subPathDescription)
          }
      }
   }
}

internal fun extractByPath(json: String?, path: String, tClass: Class<*>): ExtractValueOutcome {
   val parsedJson = JsonPath.parse(json)
   return try {
      // read only once, because a path with append() changes the document
      val extractedValue = parsedJson.read<Any?>(path)
      val configuration = parsedJson.configuration()
      val rawValue = configuration.jsonProvider().unwrap(extractedValue)
      val convertedValue = try {
         configuration.mappingProvider().map(extractedValue, tClass, configuration)
      } catch (e: MappingException) {
         if (isJsonType(tClass)) rawValue else throw e
      } catch (e: IncompatibleClassChangeError) { // json-smart, when it maps a JSON object to a class such as Integer
         if (isJsonType(tClass)) rawValue else throw e
      }
      ExtractedValue(if (isNarrowed(rawValue, convertedValue)) rawValue else convertedValue)
   } catch (_: PathNotFoundException) {
      JsonPathNotFound
   } catch (_: InvalidPathException) {
      throw AssertionError("$path is not a valid JSON path")
   }
}

/**
 * A value that cannot be read as one of these types is a mismatch. For other types, JsonPath may just not know how to
 * create them, so its error is kept.
 */
private fun isJsonType(tClass: Class<*>): Boolean =
   Number::class.java.isAssignableFrom(tClass) || tClass == String::class.java ||
      tClass == Boolean::class.javaObjectType || tClass == List::class.java || tClass == Map::class.java ||
      tClass == Nothing::class.java

/**
 * By default, JsonPath reads 8.95 as the Int 8 and 4294967297 as the Int 1.
 * A Float is skipped because 3.14f and 3.14 are different as doubles.
 */
private fun isNarrowed(rawValue: Any?, convertedValue: Any?): Boolean =
   rawValue is Number && convertedValue is Number && convertedValue !is Float &&
      rawValue.toDouble() != convertedValue.toDouble()

internal fun removeLastPartFromPath(path: String): String {
   var inSingleQuote = false
   var inDoubleQuote = false
   var bracketDepth = 0

   val index = path.indexOfLast { char ->
      when {
         char == '\'' && !inDoubleQuote -> { inSingleQuote = !inSingleQuote; false }
         char == '"' && !inSingleQuote -> { inDoubleQuote = !inDoubleQuote; false }
         inSingleQuote || inDoubleQuote -> false
         char == ']' -> { bracketDepth++; false }
         char == '[' -> { bracketDepth--; bracketDepth == 0 }
         char == '.' -> bracketDepth == 0
         else -> false
      }
   }

   return if (index != -1) path.substring(0, index) else path
}

internal sealed interface ExtractValueOutcome {

   data class ExtractedValue<T>(
      val value: T
   ) : ExtractValueOutcome


   data object JsonPathNotFound : ExtractValueOutcome
}

internal fun findValidSubPath(json: String?, path: String): JsonSubPathSearchOutcome {
   val parsedJson = JsonPath.parse(json)
   var subPath = path
   while(subPath.isNotEmpty() && subPath != "$") {
      try {
         parsedJson.read(subPath, Any::class.java)
         return JsonSubPathFound(subPath)
      } catch (_: PathNotFoundException) {
         extractPossiblePathOfJsonArray(subPath)?.let { possiblePathOfJsonArray ->
            getPossibleSizeOfJsonArray(json, possiblePathOfJsonArray.pathToArray)?.let { sizeOfJsonArray ->
               return JsonSubPathJsonArrayTooShort(
                  subPath = possiblePathOfJsonArray.pathToArray,
                  arraySize = sizeOfJsonArray,
                  expectedIndex = possiblePathOfJsonArray.index
               )
            }
         }

         subPath = when (val shorterPath = removeLastPartFromPath(subPath)) {
            subPath -> break
            else -> shorterPath
         }
      }
   }
   return JsonSubPathNotFound
}

internal fun getPossibleSizeOfJsonArray(json: String?, path: String): Int? {
   return try {
      val parsedJson = JsonPath.parse(json)
      val possibleJsonArray = parsedJson.read(path, List::class.java)
      return possibleJsonArray.size
   } catch (_: Exception) {
      null
   }
}

internal fun extractPossiblePathOfJsonArray(path: String): JsonArrayElementRef? {
   val pathElements = path.split(".")
   val lastPathElement = pathElements.last()
   val tokens = lastPathElement.split("[")
   when {
      path.last() != ']' -> return null
      tokens.size != 2 -> return null
      else -> {
         val possibleNumber = tokens[1].dropLast(1)
         possibleNumber.toIntOrNull()?.let {
            return JsonArrayElementRef(
               pathToArray = (pathElements.dropLast(1) + tokens[0]).joinToString("."),
               index = it
            )
         }
      }
   }
   return null
}

internal data class JsonArrayElementRef(
   val pathToArray: String,
   val index: Int
)

internal sealed interface JsonSubPathSearchOutcome {
   fun description(): String
}

internal data class JsonSubPathFound(
   val subPath: String
): JsonSubPathSearchOutcome {
   override fun description() = "Found shorter valid subpath: <'$subPath'>."
}

internal data class JsonSubPathJsonArrayTooShort(
   val subPath: String,
   val arraySize: Int,
   val expectedIndex: Int
): JsonSubPathSearchOutcome {
   init {
      require(arraySize >= 0) { "Array size should be non-negative, was: $arraySize" }
      require(expectedIndex >= arraySize) { "Expected index should be out of bounds for array of size $arraySize, was: $expectedIndex" }
   }
   override fun description() = "The array at path <'$subPath'> has size $arraySize, so index $expectedIndex is out of bounds."
}

internal data object JsonSubPathNotFound: JsonSubPathSearchOutcome {
   override fun description() = ""
}
