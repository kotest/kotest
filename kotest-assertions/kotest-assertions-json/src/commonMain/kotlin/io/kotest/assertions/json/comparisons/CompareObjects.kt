package io.kotest.assertions.json.comparisons

import io.kotest.assertions.json.*

internal fun compareObjects(
  path: List<String>,
  expected: JsonNode.ObjectNode,
  actual: JsonNode.ObjectNode,
  options: CompareJsonOptions,
): List<JsonError> {

   return buildList {
      if (FieldComparison.Strict == options.fieldComparison) {
         val expectedKeys = expected.elements.keys
         val actualKeys = actual.elements.keys
         val extraKeys = actualKeys - expectedKeys
         val missingKeys = expectedKeys - actualKeys

         when {
            (extraKeys.isNotEmpty() && missingKeys.isNotEmpty()) -> {
               add(JsonError.ObjectExtraAndMissingKeys(path, extraKeys, missingKeys))
            }
            (extraKeys.isNotEmpty()) -> {
               add(JsonError.ObjectExtraKeys(path, extraKeys))
            }
            (missingKeys.isNotEmpty()) -> {
               add(JsonError.ObjectMissingKeys(path, missingKeys))
            }
         }
      }

      // when using strict order mode, the order of elements in json matters, normally, we don't care
      when (options.propertyOrder) {
         PropertyOrder.Strict -> {
            if (expected.elements.keys == actual.elements.keys) {
               expected.elements.entries.withIndex().zip(actual.elements.entries).forEach { (e, a) ->
                  if (a.key != e.value.key) add(JsonError.NameOrderDiff(path, e.index, e.value.key, a.key))
                  addAll(compare(path + a.key, e.value.value, a.value, options))
               }
            } else {
               // The key sets (or their order) differ. The key-set differences are already reported
               // above when FieldComparison.Strict is in effect. We still report positional name-order
               // differences and, crucially, compare the values of keys present in both objects so that
               // genuine value mismatches are not hidden by the key-order / key-set error.
               // With FieldComparison.Lenient, extra keys may appear anywhere in the actual object and missing
               // keys are reported here, so only the order of the keys present in both objects is checked.
               val lenientFields = FieldComparison.Lenient == options.fieldComparison
               val expectedKeys = expected.elements.keys.filter { !lenientFields || it in actual.elements }
               val actualKeys = actual.elements.keys.filter { !lenientFields || it in expected.elements }
               expectedKeys.withIndex().zip(actualKeys).forEach { (e, a) ->
                  if (a != e.value) add(JsonError.NameOrderDiff(path, e.index, e.value, a))
               }
               expected.elements.entries.forEach { (name, e) ->
                  val a = actual.elements[name]
                  when {
                     a != null -> addAll(compare(path + name, e, a, options))
                     lenientFields -> add(JsonError.ObjectMissingKeys(path, setOf(name)))
                  }
               }
            }
         }

         PropertyOrder.Lenient -> {
            expected.elements.entries.forEach { (name, e) ->
               val a = actual.elements[name]
               when (a) {
                  null -> {
                     if (FieldComparison.Strict != options.fieldComparison) {
                        add(JsonError.ObjectMissingKeys(path, setOf(name)))
                     }
                  }
                  else -> {
                     addAll(compare(path + name, e, a, options))
                  }
               }
            }
         }
      }
   }
}
