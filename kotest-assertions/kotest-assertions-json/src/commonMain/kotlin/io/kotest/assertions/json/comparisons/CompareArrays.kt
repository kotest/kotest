package io.kotest.assertions.json.comparisons

import io.kotest.assertions.json.*

internal fun compareArrays(
  path: List<String>,
  expected: JsonNode.ArrayNode,
  actual: JsonNode.ArrayNode,
  options: CompareJsonOptions,
): List<JsonError> {

   if (expected.elements.size != actual.elements.size)
      return listOf(JsonError.UnequalArrayLength(path, expected.elements.size, actual.elements.size))

   return buildList {
      when (options.arrayOrder) {
         ArrayOrder.Strict -> {
            expected.elements.withIndex().zip(actual.elements.withIndex()).forEach { (a, b) ->
               addAll(compare(path + "[${a.index}]", a.value, b.value, options))
            }
         }

         /**
          * In [ArrayOrder.Lenient], we try to allow array contents to be out-of-order.
          * We do this by pairing each element in [actual] with a distinct matching element in the [expected] array.
          * Taking the first free match is not enough: with lenient options such as [FieldComparison.Lenient] a match
          * is not symmetric, so an earlier element can use up the only match of a later one. In that case the
          * earlier pairs are rearranged (augmenting paths). This will probably be slow for very big arrays.
          */
         ArrayOrder.Lenient -> {

            val matchCache = HashMap<Long, Boolean>()

            fun matches(actualIndex: Int, expectedIndex: Int): Boolean =
               matchCache.getOrPut(actualIndex.toLong() * expected.elements.size + expectedIndex) {
                  // Comparison with no error -> matching element
                  compare(path + "[$expectedIndex]", expected.elements[expectedIndex], actual.elements[actualIndex], options).isEmpty()
               }

            // pairedWith[i] is the index of the actual element paired with expected element i, or -1
            val pairedWith = IntArray(expected.elements.size) { -1 }

            fun pair(actualIndex: Int, visited: BooleanArray): Boolean {
               // a free match first, so arrays that are already in order need one comparison per element
               for (i in expected.elements.indices) {
                  if (pairedWith[i] == -1 && matches(actualIndex, i)) {
                     pairedWith[i] = actualIndex
                     return true
                  }
               }
               // otherwise take a match from an earlier element, if that element can be paired elsewhere
               for (i in expected.elements.indices) {
                  if (!visited[i] && pairedWith[i] != -1 && matches(actualIndex, i)) {
                     visited[i] = true
                     if (pair(pairedWith[i], visited)) {
                        pairedWith[i] = actualIndex
                        return true
                     }
                  }
               }
               return false
            }

            for ((i, element) in actual.elements.withIndex()) {
               if (!pair(i, BooleanArray(expected.elements.size))) {
                  add(JsonError.UnequalArrayContent(path + "[$i]", expected, element))
               }
            }
         }
      }

   }
}
