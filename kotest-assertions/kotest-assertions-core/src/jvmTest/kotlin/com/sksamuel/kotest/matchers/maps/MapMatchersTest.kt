package com.sksamuel.kotest.matchers.maps

import io.kotest.assertions.ErrorCollectionMode
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.errorCollector
import io.kotest.assertions.shouldFail
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.WordSpec
import io.kotest.core.spec.style.wordSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.Matcher
import io.kotest.matchers.and
import io.kotest.matchers.maps.containAll
import io.kotest.matchers.maps.containAnyKeys
import io.kotest.matchers.maps.containAnyValues
import io.kotest.matchers.maps.containExactly
import io.kotest.matchers.maps.haveKey
import io.kotest.matchers.maps.haveKeys
import io.kotest.matchers.maps.haveSize
import io.kotest.matchers.maps.haveValue
import io.kotest.matchers.maps.haveValues
import io.kotest.matchers.maps.mapcontain
import io.kotest.matchers.maps.matchAll
import io.kotest.matchers.maps.matchExactly
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.maps.shouldContainAll
import io.kotest.matchers.maps.shouldContainAnyKeysOf
import io.kotest.matchers.maps.shouldContainAnyValuesOf
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.maps.shouldContainKeys
import io.kotest.matchers.maps.shouldContainValue
import io.kotest.matchers.maps.shouldContainValues
import io.kotest.matchers.maps.shouldHaveKey
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.maps.shouldNotBeEmpty
import io.kotest.matchers.maps.shouldNotContain
import io.kotest.matchers.maps.shouldNotContainAll
import io.kotest.matchers.maps.shouldNotContainAnyKeysOf
import io.kotest.matchers.maps.shouldNotContainAnyValuesOf
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.maps.shouldNotContainValue
import io.kotest.matchers.maps.shouldNotContainValues
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNot
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldContainInOrder
import io.kotest.matchers.string.shouldHaveLength
import java.math.BigDecimal
import java.util.LinkedList

class MapMatchersTest : WordSpec() {

   init {

      "haveKey" should {
         "test that a map contains the given key" {
            val map = mapOf(Pair(1, "a"), Pair(2, "b"))
            map should haveKey(1)
            map.shouldContainKey(1)
            map.shouldNotContainKey(4)
            shouldThrow<AssertionError> {
               map should haveKey(3)
            }
            shouldThrow<AssertionError> {
               map.shouldContainKey(5)
            }.message.shouldBe("Map should contain key 5")
            shouldThrow<AssertionError> {
               map.shouldNotContainKey(1)
            }.message.shouldBe("Map should not contain key 1")
         }
         "support maps and mutable maps" {
            val mutable = mutableMapOf("a" to "b")
            mutable.shouldHaveKey("a")
            val map = mapOf("a" to "b")
            map.shouldHaveKey("a")
         }

         "find similarities if key not in map" {
            shouldThrow<AssertionError> {
               mapOf(
                  sweetGreenApple to 1,
                  sweetRedApple to 2,
                  sourYellowLemon to 3
               ).shouldContainKey(sweetGreenPear)
            }.message.shouldBe(
               """
            |Map should contain key Fruit(name=pear, color=green, taste=sweet)
            |Possible matches for missing key:
            |
            | expected: Fruit(name=pear, color=green, taste=sweet),
            |  but was: Fruit(name=apple, color=green, taste=sweet),
            |  The following fields did not match:
            |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
            )
         }
      }

      "haveValue" should {
         "test that a map contains the given value" {
            val map = mapOf(Pair(1, "a"), Pair(2, "b"))
            map should haveValue("a")
            map.shouldContainValue("a")
            map.shouldNotContainValue("A")
            shouldThrow<AssertionError> {
               map should haveValue("c")
            }
            shouldThrow<AssertionError> {
               map.shouldContainValue("c")
            }.message.shouldBe("Map should contain value c")
         }
         "find similarities for values not found" {
            shouldThrow<AssertionError> {
               mapOf(
                  1 to sweetGreenApple,
                  2 to sweetRedApple,
                  3 to sourYellowLemon
               ).shouldContainValue(sweetGreenPear)
            }.message.shouldBe(
               """
            |Map should contain value Fruit(name=pear, color=green, taste=sweet)
            |Possible matches for missing value:
            |
            | expected: Fruit(name=pear, color=green, taste=sweet),
            |  but was: Fruit(name=apple, color=green, taste=sweet),
            |  The following fields did not match:
            |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
            )
         }
      }

      "contain" should {
         "test that a map contains the given pair" {

            val map = mapOf(Pair(1, "a"), Pair(2, "b"))

            map shouldContain (1 to "a")
            map.shouldContain(2, "b")
            map.shouldNotContain(3, "A")
            map shouldContain (1 to "a")
            map shouldNotContain (3 to "A")

            shouldThrow<AssertionError> {
               map.shouldContain(1, "c")
            }.message.shouldBe(
               """Map should contain mapping 1=c but value was different.
expected:<"c"> but was:<"a">"""
            )

            shouldThrow<AssertionError> {
               map.shouldContain(4, "e")
            }.message.shouldBe("Map should contain mapping 4=e but key was not in the map.")

            shouldThrow<AssertionError> {
               map should mapcontain(2, "a")
            }.message.shouldBe(
               """Map should contain mapping 2=a but value was different.

Same value found for the following entries: [1=a]
expected:<"a"> but was:<"b">"""
            )
         }
         "print a similar key when no exact match" {
            val message = shouldThrow<AssertionError> {
               mapOf(sweetGreenApple to 1, sweetRedApple to 2) should mapcontain(sweetGreenPear, 1)
            }.message
            message shouldContain """
               | expected: Fruit(name=pear, color=green, taste=sweet),
               |  but was: Fruit(name=apple, color=green, taste=sweet),
               |  The following fields did not match:
               |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
         }
         "print entries with same value" {
            val message = shouldThrow<AssertionError> {
               mapOf(sweetGreenApple to 1, sweetRedApple to 2) should mapcontain(sweetGreenPear, 1)
            }.message
            message shouldContain """
               |Same value found for the following entries: [Fruit(name=apple, color=green, taste=sweet)=1]
            """.trimMargin()
         }
         "print entries with similar values" {
            val message = shouldThrow<AssertionError> {
               mapOf(1 to sweetGreenApple, 2 to sweetRedApple) should mapcontain(3, sweetGreenPear)
            }.message
            message shouldContain """
               | expected: Fruit(name=pear, color=green, taste=sweet),
               |  but was: Fruit(name=apple, color=green, taste=sweet),
               |  The following fields did not match:
               |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
         }
         "fail for key not in map and null value" {
            val map = mapOf("apple" to "green")
            shouldThrow<AssertionError> {
               map shouldContain ("lemon" to null)
            }.message.shouldBe("Map should contain mapping lemon=null but key was not in the map.")
         }
         "pass for key not in map and null value" {
            val map = mapOf("apple" to "green")
            map shouldNotContain ("lemon" to null)
         }
         "expose different types that print identically" {
            val thrown = shouldThrow<AssertionError> {
               mapOf("a" to BigDecimal("1.5")) shouldContain ("a" to 1.5)
            }
            thrown.message.shouldBe("""Map should contain mapping a=1.5 but value was different.
expected:kotlin.Double<1.5> but was:java.math.BigDecimal<1.5>"""
            )
         }
      }

      "haveKeys" should {
         "test that a map contains all given keys" {
            val map = mapOf(Pair(1, "a"), Pair(2, "b"), Pair(3, "c"))
            map should haveKeys(1, 3)
            map should haveKeys(1, 2, 3)
            map.shouldContainKeys(1, 3)
            map.shouldContainKeys(1, 2, 3)
            shouldThrow<AssertionError> {
               map should haveKeys(4)
            }
            shouldThrow<AssertionError> {
               map should haveKeys(1, 4)
            }
            shouldThrow<AssertionError> {
               map.shouldContainKeys(1, 4, 5, 6)
            }.message.shouldBe("Map did not contain the keys 4, 5, 6")
         }

         "find similar keys for keys not in map" {
            shouldThrow<AssertionError> {
               mapOf(
                  sweetGreenApple to 1,
                  sweetRedApple to 2,
                  sourYellowLemon to 3
               ).shouldContainKeys(sweetGreenApple, sweetGreenPear)
            }.message.shouldBe(
               """
            |Map did not contain the keys Fruit(name=pear, color=green, taste=sweet)
            |Possible matches for missing keys:
            |
            | expected: Fruit(name=pear, color=green, taste=sweet),
            |  but was: Fruit(name=apple, color=green, taste=sweet),
            |  The following fields did not match:
            |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
            )
         }
      }

      "haveValues" should {
         "test that a map contains all given values" {
            val map = mapOf(Pair(1, "a"), Pair(2, "b"), Pair(3, "c"))
            map should haveValues("b", "c")
            map should haveValues("a", "b", "c")
            map.shouldContainValues("b", "c")
            map.shouldContainValues("a", "b", "c")
            shouldThrow<AssertionError> {
               map should haveValues("a", "d")
            }
            shouldThrow<AssertionError> {
               map should haveValues("d")
            }
            shouldThrow<AssertionError> {
               map.shouldContainValues("d")
            }.message.shouldBe("Map did not contain the values d")
            shouldThrow<AssertionError> {
               map.shouldNotContainValues("a", "b")
            }.message.shouldBe("Map should not contain the values a, b")
         }
      }

      "containValues" should {
         "find similarities for values not found" {
            shouldThrow<AssertionError> {
               mapOf(
                  1 to sweetGreenApple,
                  2 to sweetRedApple,
                  3 to sourYellowLemon
               ).shouldContainValues(sweetGreenApple, sweetGreenPear)
            }.message.shouldBe(
               """
            |Map did not contain the values Fruit(name=pear, color=green, taste=sweet)
            |Possible matches for missing values:
            |
            | expected: Fruit(name=pear, color=green, taste=sweet),
            |  but was: Fruit(name=apple, color=green, taste=sweet),
            |  The following fields did not match:
            |    "name" expected: <"pear">, but was: <"apple">
            """.trimMargin()
            )
         }
      }

      "containAnyKeys" should {
         "test that a map contains any of the given keys" {
            val map = mapOf("a" to 1, "b" to 2, "c" to 3)
            map should containAnyKeys("a", "x", "y")
            map should containAnyKeys("a", "b", "c")
            map should containAnyKeys("a", "b")
            map.shouldContainAnyKeysOf("a", "c")
            shouldThrow<AssertionError> {
               map should containAnyKeys("x", "y", "z")
            }
            shouldThrow<AssertionError> {
               map.shouldContainAnyKeysOf("x", "y")
            }
            shouldThrow<AssertionError> {
               map.shouldNotContainAnyKeysOf("a", "y")
            }
         }
         "find similar keys if no exact matches" {
            shouldThrow<AssertionError> {
               mapOf(
                  sweetGreenApple to 0,
                  sweetRedApple to 1,
                  sourYellowLemon to 2
               ) should containAnyKeys(sweetGreenPear, bitterPurplePlum)
            }.message.shouldContainInOrder(
               "Possible matches for missing keys:",
               "expected: Fruit(name=pear, color=green, taste=sweet),",
               "but was: Fruit(name=apple, color=green, taste=sweet),",
               "The following fields did not match:",
               """"name" expected: <"pear">, but was: <"apple">""",
            )
         }
      }

      "containAnyValues" should {
         "test that a map contains any of the given values" {
            val map = mapOf("a" to 1, "b" to 2, "c" to 3)
            map should containAnyValues(1, 23, 24)
            map should containAnyValues(1, 2, 3)
            map should containAnyValues(3, 2)
            map.shouldContainAnyValuesOf(2, 3)
            shouldThrow<AssertionError> {
               map should containAnyValues(9, 8, 7)
            }
            shouldThrow<AssertionError> {
               map.shouldContainAnyValuesOf(4, 5)
            }
            shouldThrow<AssertionError> {
               map.shouldNotContainAnyValuesOf(1, 5)
            }
         }
      }
      "containAll" should {
         "test that a map contains all given pairs" {
            val map = mapOf(Pair(1, "a"), Pair(2, "b"), Pair(3, "c"))
            map should containAll(mapOf(1 to "a", 3 to "c"))
            map should containAll(mapOf(3 to "c"))
            map.shouldContainAll(mapOf(1 to "a", 3 to "c"))
            map.shouldNotContainAll(mapOf(1 to "a", 3 to "h"))
         }
         "test empty map" {
            emptyMap<Any, Any>() should containAll(emptyMap())
            emptyMap<Any, Any>().shouldContainAll(emptyMap())
         }
         "test assertion that map does not contain entries from the given map" {
            val e = shouldThrow<AssertionError> {
               emptyMap<Any, Any>() should containAll(mapOf<Any, Any>("\$a" to 1))
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf()
          |should contain all of:
          |  mapOf("\${'$'}a" to 1)
          |but differs by:
          |  missing keys:
          |    "\${'$'}a"
          |
            """.trimMargin()
         }
         "test when map contains extra entries" {
            mapOf("a" to 1, "b" to 2) should (
               containAll(mapOf("a" to 1)) and containAll(mapOf("b" to 2))
               )
         }
         "test assertion when map contains different value type" {
            val e = shouldThrow<AssertionError> {
               mapOf("a" to 1) should containAll(mapOf<String, Any>("a" to 1L))
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf("a" to 1)
          |should contain all of:
          |  mapOf("a" to 1L)
          |but differs by:
          |  different values:
          |    "a":
          |      expected:
          |        1L
          |      but was:
          |        1
          |
            """.trimMargin()
         }
         "test that a map with nested map contains all entries from the given map" {
            val map = mapOf("a" to mapOf("b" to 2))
            map should containAll(mapOf("a" to mapOf("b" to 2)))
            val e = shouldThrow<AssertionError> {
               map should containAll(mapOf("a" to mapOf("b" to 3)))
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf("a" to mapOf("b" to 2))
          |should contain all of:
          |  mapOf("a" to mapOf("b" to 3))
          |but differs by:
          |  different values:
          |    "a":
          |      different values:
          |        "b":
          |          expected:
          |            3
          |          but was:
          |            2
          |
            """.trimMargin()
         }
         "test that extra entries in a nested map are ignored" {
            val map = mapOf("a" to mapOf("b" to 2, "c" to mapOf("d" to 3, "e" to 4)), "f" to 5)
            map should containAll(mapOf("a" to mapOf("b" to 2)))
            map should containAll(mapOf("a" to mapOf("c" to mapOf("d" to 3))))
            map.shouldNotContainAll(mapOf("a" to mapOf("b" to 2, "z" to 6)))
            map shouldNot containExactly(mapOf("a" to mapOf("b" to 2), "f" to 5))
         }
         "test shouldNot assertion" {
            val e = shouldThrow<AssertionError> {
               mapOf("a" to 1, "b" to 2) shouldNot containAll(mapOf("a" to 1))
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf("a" to 1, "b" to 2)
          |should not contain all of:
          |  mapOf("a" to 1)
          |but contains
          |
            """.trimMargin()
         }
      }

      "containExactly" should {
         "test empty map" {
            emptyMap<Any, Any>() should containExactly(emptyMap())
            emptyMap<Any, Any>().shouldContainExactly(emptyMap())
         }
         "test assertion that a map contains extra keys" {
            val e = shouldThrow<AssertionError> {
               mapOf("a" to 1) should containExactly(emptyMap<String, Any>())
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf("a" to 1)
          |should be equal to:
          |  mapOf()
          |but differs by:
          |  extra keys:
          |    "a"
          |
            """.trimMargin()
         }
         "test assertion that a map contains extra keys and find similarities" {
            val e = shouldThrow<AssertionError> {
               mapOf(
                  sweetGreenApple to 1
               ) should containExactly(mapOf(sweetGreenPear to 1))
            }
            e.message shouldBe """
            |
            |Actual:
            |  mapOf(Fruit(name=apple, color=green, taste=sweet) to 1)
            |should be equal to:
            |  mapOf(Fruit(name=pear, color=green, taste=sweet) to 1)
            |but differs by:
            |  missing keys:
            |    Fruit(name=pear, color=green, taste=sweet)
            |  extra keys:
            |    Fruit(name=apple, color=green, taste=sweet)
            |
            |Possible matches for missing keys:
            |
            | expected: Fruit(name=pear, color=green, taste=sweet),
            |  but was: Fruit(name=apple, color=green, taste=sweet),
            |  The following fields did not match:
            |    "name" expected: <"pear">, but was: <"apple">
              """.trimMargin()
         }
         "test shouldNot assertion" {
            val e = shouldThrow<AssertionError> {
               val arrayList: List<Int> = arrayListOf(1)
               val linkedList = LinkedList<Int>()
               linkedList.push(1)
               mapOf("a" to arrayList) shouldNot containExactly(mapOf("a" to linkedList))
               mapOf("a" to arrayList) shouldNot containExactly("a" to linkedList)
            }
            e.message shouldBe """
          |
          |Actual:
          |  mapOf("a" to listOf(1))
          |should not be equal to:
          |  mapOf("a" to listOf(1))
          |but equals
          |
            """.trimMargin()
         }
      }
      "be empty" should {
         "Work on an empty map" {
            emptyMap<String, String>().shouldBeEmpty()
         }

         "Fail on a non empty map" {
            shouldThrow<AssertionError> {
               mapOf("Foo" to "Bar").shouldBeEmpty()
            }
         }
      }

      "Not be empty" should {
         "Fail on an empty map" {
            shouldThrow<AssertionError> {
               emptyMap<String, String>().shouldNotBeEmpty()
            }
         }

         "Pass on a non empty map" {
            mapOf("Foo" to "Bar").shouldNotBeEmpty()
         }
      }

      "haveSize" should {
         "test that a map has given size" {
            val map = mapOf(1 to "a", 2 to "b")
            map should haveSize(2)
            map shouldHaveSize (2)
            shouldThrow<AssertionError> {
               map should haveSize(3)
            }
            shouldThrow<AssertionError> {
               map shouldHaveSize (3)
            }
         }
      }

      "map comparision" should {
         "give formatted error in case of failure assertion error with shouldBeEqualTo" {
            val map1 = mapOf(
               "Key1" to "Val11",
               "Key2" to "Val21",
               "Key3" to "Val31",
               "Key4" to "Val41",
               "Key5" to "Val51",
               "Key6" to "Val61",
               "Key7" to "Val71",
               "Key8" to "Val81",
            )

            val map2 = mapOf(
               "Key1" to "Val11",
               "Key2" to "Val22",
               "Key3" to "Val32",
               "Key4" to "Val42",
               "Key5" to "Val52",
               "Key6" to "Val62",
               "Key7" to "Val72",
               "Key8" to "Val82",
            )

            val assertionError = shouldThrow<AssertionError> { map1 shouldBe map2 }

            assertionError.message shouldBe """Values differed at keys Key2, Key3, Key4, Key5, Key6, Key7, Key8
expected:<{
  "Key1" = "Val11",
  "Key2" = "Val22",
  "Key3" = "Val32",
  "Key4" = "Val42",
  "Key5" = "Val52",
  "Key6" = "Val62",
  "Key7" = "Val72",
  "Key8" = "Val82"
}> but was:<{
  "Key1" = "Val11",
  "Key2" = "Val21",
  "Key3" = "Val31",
  "Key4" = "Val41",
  "Key5" = "Val51",
  "Key6" = "Val61",
  "Key7" = "Val71",
  "Key8" = "Val81"
}>"""
         }
      }

      include(matchMapTests("matchAll"))

      "matchAll" should {
         "extra keys in map are ignored" {
            mapOf("key1" to "value1", "key2" to "value2") should matchAll("key1" to {})
         }

         "allow dynamic matchers" {
            val map = mapOf("key1" to "value1", "key2" to "value2")
            map should matchAll(mapOf("key1" to { it shouldBe "value1" }))
            map should matchAll(buildMap {
               put("key2") { it shouldBe "value2" }
            })
         }
      }

      include(matchMapTests("matchExactly"))

      "matchExactly" should {
         "extra keys in map are not allowed" {
            shouldFail {
               mapOf("key1" to "value1", "key2" to "value2") should matchExactly("key1" to {})
            }
         }

         "allow dynamic matchers" {
            val map = mapOf("key1" to "value1", "key2" to "value2")
            map should matchExactly(mapOf("key1" to { it shouldBe "value1" }, "key2" to { it shouldBe "value2" }))
            map should matchExactly(buildMap {
               put("key1") { it shouldBe "value1" }
               put("key2") { it shouldBe "value2" }
            })
         }
      }
   }
}

private fun matchMapTests(contextName: String) = wordSpec {

   fun <K, V> matcher(vararg expected: Pair<K, (V) -> Unit>): Matcher<Map<K, V>> {
      return when (contextName) {
         "matchAll" -> matchAll(*expected)
         "matchExactly" -> matchExactly(*expected)
         else -> throw IllegalArgumentException()
      }
   }

   contextName should {
      "empty map is matched by empty matchers" {
         emptyMap<String, String>() should matcher()
      }

      "empty map is matched by empty matchers - negated" {
         shouldThrow<AssertionError> {
            emptyMap<String, String>() shouldNot matcher()
         }
      }

      "works correctly within assertSoftly" {
         val message = shouldFail {
            assertSoftly {
               mapOf("key" to "hi") should matcher("key" to { it shouldHaveLength 4 })
            }
         }.message
         message shouldBe "Expected map to match all assertions. Missing keys were=[], Mismatched values were=[(key, \"hi\" should have length 4, but instead was 2)], Unexpected keys were []."
      }

      "keep earlier soft failures when a value assertion uses assertSoftly" {
         shouldFail {
            assertSoftly {
               100 shouldBe 200
               mapOf("a" to 2) should matcher("a" to { assertSoftly { it shouldBe 2 } })
            }
         }.message shouldBe "expected:<200> but was:<100>"
      }

      "keep earlier soft failures and still fail when negated" {
         val message = shouldFail {
            assertSoftly {
               100 shouldBe 200
               mapOf("a" to 2) shouldNot matcher("a" to { assertSoftly { it shouldBe 2 } })
            }
         }.message
         message shouldContain "expected:<200> but was:<100>"
         message shouldContain "Expected map to not match all assertions."
      }

      "keep the error collection mode of an inspector" {
         listOf(mapOf("a" to 2)).forAll { map ->
            map should matcher(
               "a" to { errorCollector.getCollectionMode() shouldBe ErrorCollectionMode.InspectorHard }
            )
         }
      }

      "empty map is not matched by matcher" {
         emptyMap<String, String>() shouldNot matcher("key" to { it shouldBe "value" })
      }

      "can match value" {
         mapOf("key" to "value") should matcher("key" to { it shouldBe "value" })
      }

      "can match null value" {
         mapOf("key" to null) should matcher("key" to { it shouldBe null })
      }

      "match negated" {
         mapOf("key" to "value") shouldNot matcher("otherKey" to { it shouldBe "value" })
         mapOf("key" to "value") shouldNot matcher("key" to { it shouldBe "otherValue" })
      }

      "fail if key is not present" {
         shouldThrow<AssertionError> {
            emptyMap<String, String>() should matcher("key" to { it shouldBe "value" })
         }.also {
            it.message shouldBe "Expected map to match all assertions. Missing keys were=[key], Mismatched values were=[], Unexpected keys were []."
         }
      }

      "fail if value is not matched" {
         shouldThrow<AssertionError> {
            mapOf("key" to "otherValue") should matcher("key" to { it shouldBe "value" })
         }.also {
            it.message shouldBe """Expected map to match all assertions. Missing keys were=[], Mismatched values were=[(key, expected:<value> but was:<otherValue>)], Unexpected keys were []."""
         }
      }
   }
}
