package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.ConfigMapBuilder
import io.fabric8.kubernetes.api.model.HasMetadata
import io.fabric8.kubernetes.api.model.PodBuilder
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.should
import io.kotest.matchers.shouldNot
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class DiffMatchersTest : FreeSpec({

   fun configMap(name: String, data: Map<String, String>): HasMetadata = ConfigMapBuilder()
      .withNewMetadata()
      .withName(name)
      .withNamespace("default")
      .endMetadata()
      .addToData(data)
      .build()

   "pass when resources are identical" {
      configMap("app", mapOf("key" to "value")) should haveNoDiffTo(configMap("app", mapOf("key" to "value")))
   }

   "report only the differing fields" {
      val error = shouldThrow<AssertionError> {
         configMap("app", mapOf("key" to "one")) should haveNoDiffTo(configMap("app", mapOf("key" to "two")))
      }
      error.message shouldContain "- data.key: expected two but was one"
      error.message shouldNotContain "metadata.name"
   }

   "report missing and unexpected fields" {
      val error = shouldThrow<AssertionError> {
         configMap("app", mapOf("extra" to "value")) should haveNoDiffTo(configMap("app", mapOf("missing" to "value")))
      }
      error.message shouldContain "data.extra: expected to be missing"
      error.message shouldContain "data.missing: expected"
   }

   "diff list fields by index" {
      val actual = PodBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .withNewSpec()
         .addNewContainer()
         .withName("main")
         .withImage("app:1.0")
         .endContainer()
         .endSpec()
         .build()
      val expected = PodBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .withNewSpec()
         .addNewContainer()
         .withName("main")
         .withImage("app:2.0")
         .endContainer()
         .endSpec()
         .build()

      val error = shouldThrow<AssertionError> { actual should haveNoDiffTo(expected) }
      error.message shouldContain "spec.containers[0].image: expected app:2.0 but was app:1.0"
   }

   "ignore generated fields with the built-in transformer" {
      val expected = configMap("app", mapOf("key" to "value"))
      val actual = configMap("app", mapOf("key" to "value"))
      actual.metadata.uid = "actual-uid"
      actual.metadata.resourceVersion = "1"
      actual.metadata.creationTimestamp = "2025-01-01T00:00:00Z"
      expected.metadata.uid = "expected-uid"
      expected.metadata.resourceVersion = "2"

      actual should haveNoDiffTo(expected, ignoreGeneratedFields())
      shouldThrow<AssertionError> { actual should haveNoDiffTo(expected) }
   }

   "ignore status with the built-in transformer" {
      val actual = PodBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .withNewSpec()
         .addNewContainer()
         .withName("main")
         .withImage("app:1.0")
         .endContainer()
         .endSpec()
         .withNewStatus()
         .withPhase("Running")
         .endStatus()
         .build()
      val expected = PodBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .withNewSpec()
         .addNewContainer()
         .withName("main")
         .withImage("app:1.0")
         .endContainer()
         .endSpec()
         .withNewStatus()
         .withPhase("Pending")
         .endStatus()
         .build()

      actual should haveNoDiffTo(expected, ignoreStatus())
      actual shouldNot haveNoDiffTo(expected)
   }

   "ignore custom paths" {
      val expected = configMap("app", mapOf("key" to "one"))
      val actual = configMap("app", mapOf("key" to "two"))

      actual should haveNoDiffTo(expected, ignore("data"))
   }
})
