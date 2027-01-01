package io.kotest.assertions.json.schema

import io.kotest.assertions.shouldFail
import io.kotest.common.ExperimentalKotest
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

@OptIn(ExperimentalKotest::class)
class ArraySchemaTest : FunSpec(
   {
      val numberArray = jsonSchema { array { number() } }

      val person = jsonSchema {
         obj {
            withProperty("name") { string() }
            withProperty("age") { number() }
         }
      }

      val personArray = jsonSchema { array { person() } }

      test("Array with correct elements match") {
         """[1, 2]""" shouldMatchSchema numberArray
      }

      test("Problems compound") {
         shouldFail { """["one", "two"]""" shouldMatchSchema numberArray }.message shouldBe """
            $[0] => Expected number, but was string
            $[1] => Expected number, but was string
         """.trimIndent()
      }

      test("empty array is ok") {
         "[]" shouldMatchSchema personArray
      }

      test("array with partial inner match is not ok") {
         val missingAge =
            """
            [
               { "name": "bob" },
               { "name": "bob", "age": 3 },
               { "name": "bob" }
            ]
            """.trimIndent()

         missingAge shouldNotMatchSchema personArray

         shouldFail { missingAge shouldMatchSchema personArray }.message shouldBe """
            $[0].age => Expected number, but was undefined
            $[2].age => Expected number, but was undefined
         """.trimIndent()
      }

      test("Should parse schema with min,max values") {
         val schema = parseSchema(
            """
               { "type": "array", "minItems": 2, "maxItems": 3, "elementType": {"type": "number"} }
            """.trimIndent()
         )
         "[1]" shouldNotMatchSchema schema
      }

      test("Array size smaller than minItems") {
         val array = "[1]"
         val sizeBoundedArray = jsonSchema {
            array(minItems = 2, maxItems = 3) { number() }
         }
         array shouldNotMatchSchema sizeBoundedArray
         shouldFail { array shouldMatchSchema sizeBoundedArray }.message shouldBe """
            $ => Expected items between 2 and 3, but was 1
         """.trimIndent()
      }

      test("Array size larger than maxItems") {
         val array = "[1,2]"
         val sizeBoundedArray = jsonSchema {
            array(minItems = 0, maxItems = 1) { number() }
         }
         array shouldNotMatchSchema sizeBoundedArray
         shouldFail { array shouldMatchSchema sizeBoundedArray }.message shouldBe """
            $ => Expected items between 0 and 1, but was 2
         """.trimIndent()
      }

      test("Should parse schema with matcher unique") {
         val schema = parseSchema(
            """
               { "type": "array", "uniqueItems": true, "elementType": {"type": "number"} }
            """
         )
         "[1,1]" shouldNotMatchSchema schema
      }

      test("Array not unique") {
         val array = "[1,1]"
         val uniqueArray = jsonSchema {
            array(uniqueItems = true) { number() }
         }
         array shouldNotMatchSchema uniqueArray
         shouldFail { array shouldMatchSchema uniqueArray }
            .message shouldBe "$ => Sequence should be unique, but has:\nNumberNode(content=1) at indexes: [0, 1]"
      }

      test("Array with numerically equal numbers is not unique") {
         val schema = jsonSchema { array(uniqueItems = true) { number() } }
         "[1, 1.0]" shouldNotMatchSchema schema
         shouldFail { "[1, 1.0]" shouldMatchSchema schema }
            .message shouldBe "$ => Sequence should be unique, but has:\nNumberNode(content=1) at indexes: [0, 1]"
      }

      test("Array with zero and negative zero is not unique") {
         val schema = jsonSchema { array(uniqueItems = true) { number() } }
         "[0, -0]" shouldNotMatchSchema schema
      }

      test("Array with exponent and plain notation is not unique") {
         val schema = parseSchema(
            """
               { "type": "array", "uniqueItems": true, "elementType": {"type": "number"} }
            """
         )
         "[1e3, 1000]" shouldNotMatchSchema schema
      }

      test("Array with numerically equal objects is not unique") {
         val schema = jsonSchema {
            array(uniqueItems = true) { obj { withProperty("a") { number() } } }
         }
         """[{"a": 1}, {"a": 1.0}]""" shouldNotMatchSchema schema
      }

      test("Array with numerically distinct numbers stays unique") {
         val schema = jsonSchema { array(uniqueItems = true) { number() } }
         "[1, 1.1]" shouldMatchSchema schema
         "[1, 2]" shouldMatchSchema schema
      }

      test("Array with a number and its string form stays unique") {
         // no elementType: only uniqueness is under test, so the string must not violate the schema
         val schema = jsonSchema { array(uniqueItems = true) }
         "[1, \"1\"]" shouldMatchSchema schema
      }

      test("Array not contains string") {
         val array = "[1,1]"
         val containsStringArray = jsonSchema {
            array(contains = containsSpec { string() })
         }
         "[\"bob\"]" shouldMatchSchema containsStringArray
         shouldFail { array shouldMatchSchema containsStringArray }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0] => Expected string, but was number
            	$[1] => Expected string, but was number
            """.trimIndent()
      }

      test("Should parse schema with contains") {
         val schema = parseSchema(
            """
               { "type": "array", "contains": {"type": "number"} }
            """.trimIndent()
         )
         shouldFail { "[\"bob\"]" shouldMatchSchema schema }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0] => Expected number, but was string
         """.trimIndent()
      }

      test("Should parse schema with non primitive contains") {
         val schema = parseSchema(
            """
               { "type": "array", "contains": {"type": "object", "properties": { "name": { "type": "string" }}}}
            """.trimIndent()
         )
         shouldFail { "[\"bob\"]" shouldMatchSchema schema }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0] => Expected object, but was string
         """.trimIndent()
         shouldFail { "[\"life\", {\"name\": 1}]" shouldMatchSchema schema }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0] => Expected object, but was string
            	$[1].name => Expected string, but was number
         """.trimIndent()
         "[\"life\", \"universe\", \"everything\", {\"name\": \"bob\"}]" shouldMatchSchema schema
      }

      test("Array contains strings and numbers") {
         val array = "[\"life\", \"universe\", \"everything\", 42]"
         val containsStringArray = jsonSchema {
            array(contains = containsSpec { number() })
         }
         array shouldMatchSchema containsStringArray
      }

      test("Array not contains person") {
         val array = "[\"life\", 42]"
         val containsPersonArray = jsonSchema {
            array(contains = containsSpec { person() })
         }
         shouldFail { array shouldMatchSchema containsPersonArray }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0] => Expected object, but was string
            	$[1] => Expected object, but was number
         """.trimIndent()
      }

      test("Array contains person with wrong age type") {
         val array = "[{\"name\": \"bob\", \"age\": \"wrong\"}]"
         val containsPersonArray = jsonSchema {
            array(contains = containsSpec { person() })
         }
         shouldFail { array shouldMatchSchema containsPersonArray }.message shouldBe """
            $ => Expected some item to match contains-specification:
            	$[0].age => Expected number, but was string
         """.trimIndent()
      }

      test("Should parse schema with max and min contains ") {
         val schema = parseSchema(
            """
               { "type": "array", "contains": {"type": "number", "minContains": 1, "maxContains": 2} }
            """.trimIndent()
         )
         shouldFail { "[1,2,3]" shouldMatchSchema schema }.message shouldBe """
            $ => Expected items of type number between 1 and 2, but found 3
         """.trimIndent()
      }

      test("Array contains exceed maxContains") {
         val array = "[1,1,1,3,1,5]"
         val maxContains = jsonSchema {
            array(contains = containsSpec(maxContains = 4) { number() })
         }
         shouldFail { array shouldMatchSchema maxContains }.message shouldBe """
            $ => Expected items of type number between 1 and 4, but found 6
            """.trimIndent()
      }

      test("Array contains does not exceeds minContains") {
         val array = "[1,1]"
         val minContains = jsonSchema {
            array(contains = containsSpec(minContains = 4) { number() })
         }
         shouldFail { array shouldMatchSchema minContains }.message shouldBe """
            $ => Expected items of type number between 4 and 2147483647, but found 2
            """.trimIndent()
      }

      test("minContains zero accepts an array with no matching items (dsl)") {
         val schema = jsonSchema {
            array(contains = containsSpec(minContains = 0) { string() })
         }
         "[1, 2]" shouldMatchSchema schema
      }

      test("minContains zero accepts an empty array (dsl)") {
         val schema = jsonSchema {
            array(contains = containsSpec(minContains = 0) { string() })
         }
         "[]" shouldMatchSchema schema
      }

      test("minContains zero accepts an array with no matching items (parsed schema)") {
         val schema = parseSchema(
            """{ "type": "array", "contains": {"type": "string"}, "minContains": 0 }"""
         )
         "[1, 2]" shouldMatchSchema schema
      }

      test("minContains zero still enforces maxContains") {
         val schema = parseSchema(
            """{ "type": "array", "contains": {"type": "string"}, "minContains": 0, "maxContains": 1 }"""
         )
         shouldFail { """["a", "b"]""" shouldMatchSchema schema }.message shouldBe """
            $ => Expected items of type string between 0 and 1, but found 2
         """.trimIndent()
      }

      test("minContains zero inside the contains schema is honored") {
         val schema = parseSchema(
            """{ "type": "array", "contains": {"type": "string", "minContains": 0} }"""
         )
         "[1, 2]" shouldMatchSchema schema
      }

      test("array-level maxContains takes precedence over the contains schema value") {
         val schema = parseSchema(
            """{ "type": "array", "contains": {"type": "string", "maxContains": 1}, "maxContains": 2 }"""
         )
         """["a", "b"]""" shouldMatchSchema schema
      }

      test("Array without contains and elementType") {
         val array = jsonSchema {
            array()
         }
         "[1, \"bob\"]" shouldMatchSchema array
      }

      test("prefixItems validates each position against specific schema") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number(), string()))
         }
         "[1, \"hello\"]" shouldMatchSchema tupleSchema
      }

      test("prefixItems fails when item at position has wrong type") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number(), string()))
         }
         shouldFail { "[\"wrong\", \"hello\"]" shouldMatchSchema tupleSchema }.message shouldBe """
            $[0] => Expected number, but was string
         """.trimIndent()
      }

      test("prefixItems only validates up to number of prefix schemas") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number()))
         }
         // extra items beyond prefix are unconstrained when no elementType
         "[1, \"anything\", true]" shouldMatchSchema tupleSchema
      }

      test("prefixItems with elementType validates additional items against elementType") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number()), typeBuilder = { string() })
         }
         "[1, \"hello\", \"world\"]" shouldMatchSchema tupleSchema
         shouldFail { "[1, 2, 3]" shouldMatchSchema tupleSchema }.message shouldBe """
            $[1] => Expected string, but was number
            $[2] => Expected string, but was number
         """.trimIndent()
      }

      test("prefixItems shorter than array does not fail when no elementType") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number(), string()))
         }
         // array has 4 elements but only 2 prefix schemas - extra 2 are unconstrained
         "[1, \"hello\", true, null]" shouldMatchSchema tupleSchema
      }

      test("prefixItems fails all position violations") {
         val tupleSchema = jsonSchema {
            array(prefixItems = listOf(number(), string(), boolean()))
         }
         shouldFail { "[\"x\", 1, \"y\"]" shouldMatchSchema tupleSchema }.message shouldBe """
            $[0] => Expected number, but was string
            $[1] => Expected string, but was number
            $[2] => Expected boolean, but was string
         """.trimIndent()
      }

      test("Should parse schema with prefixItems") {
         val schema = parseSchema(
            """
            {
               "type": "array",
               "prefixItems": [
                  {"type": "number"},
                  {"type": "string"}
               ]
            }
            """.trimIndent()
         )
         "[1, \"hello\"]" shouldMatchSchema schema
         shouldFail { "[\"wrong\", \"hello\"]" shouldMatchSchema schema }.message shouldBe """
            $[0] => Expected number, but was string
         """.trimIndent()
      }
   }
)
