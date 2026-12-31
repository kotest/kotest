package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.ConfigMapBuilder
import io.fabric8.kubernetes.api.model.OwnerReferenceBuilder
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNot
import io.kotest.matchers.string.shouldContain

class MetadataMatchersTest : FreeSpec({

   val configMap = ConfigMapBuilder()
      .withNewMetadata()
      .withName("app")
      .withNamespace("default")
      .endMetadata()
      .build()

   "haveName" {
      configMap.metadata should haveName("app")
      configMap.metadata shouldNot haveName("other")
      shouldThrow<AssertionError> { configMap.metadata should haveName("other") }
   }

   "haveNamespace" {
      configMap.metadata should haveNamespace("default")
      configMap.metadata shouldNot haveNamespace("kube-system")
      shouldThrow<AssertionError> { configMap.metadata should haveNamespace("kube-system") }
   }

   "haveNamespacedName" {
      configMap.metadata should haveNamespacedName("default/app")
      configMap.metadata shouldNot haveNamespacedName("default/other")
      shouldThrow<AssertionError> { configMap.metadata should haveNamespacedName("default/other") }
   }

   "haveNamespacedName rejects malformed input" {
      shouldThrow<IllegalArgumentException> { haveNamespacedName("no-separator") }
   }

   "haveOwnerReferences" {
      val ownerRef = OwnerReferenceBuilder()
         .withApiVersion("v1")
         .withKind("Deployment")
         .withName("owner")
         .withUid("uid-1")
         .build()
      val otherRef = OwnerReferenceBuilder()
         .withApiVersion("v1")
         .withKind("Pod")
         .withName("other")
         .withUid("uid-2")
         .build()
      val owned = ConfigMapBuilder()
         .withNewMetadata()
         .withName("app")
         .withOwnerReferences(ownerRef)
         .endMetadata()
         .build()

      owned.metadata should haveOwnerReferences(ownerRef)
      owned.metadata shouldNot haveOwnerReferences(otherRef)
      shouldThrow<AssertionError> { owned.metadata should haveOwnerReferences(otherRef) }
   }

   "haveOwnerReferences requires at least one reference" {
      shouldThrow<IllegalArgumentException> { haveOwnerReferences() }
   }

   "haveMetadata with a matcher" {
      configMap should haveMetadata(haveName("app"))
      configMap should haveMetadata(haveNamespacedName("default/app"))
      shouldThrow<AssertionError> { configMap should haveMetadata(haveName("other")) }
   }

   "haveMetadata fails on missing metadata" {
      val bare = ConfigMapBuilder().build()
      val error = shouldThrow<AssertionError> { bare should haveMetadata(haveName("app")) }
      error.message shouldContain "has no metadata"
   }

   "haveMetadata with a block" {
      configMap should haveMetadata {
         name shouldBe "app"
         namespace shouldBe "default"
      }
      shouldThrow<AssertionError> {
         configMap should haveMetadata {
            name shouldBe "other"
         }
      }
   }
})
