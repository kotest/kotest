package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.ConfigMapBuilder
import io.fabric8.kubernetes.api.model.PodBuilder
import io.fabric8.kubernetes.api.model.PodSpec
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.should
import io.kotest.matchers.string.shouldContain

class SpecStatusMatchersTest : FreeSpec({

   val pod = PodBuilder()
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

   "haveSpec" {
      pod should haveSpec(haveContainerImage("app:1.0"))
   }

   "haveSpec reports a failing inner matcher" {
      val error = shouldThrow<AssertionError> {
         pod should haveSpec(haveContainerImage("app:2.0"))
      }
      error.message shouldContain "spec should match the given matcher"
      error.message shouldContain "container image should be app:2.0"
   }

   "haveStatus" {
      pod should haveStatus(havePhase("Running"))
      shouldThrow<AssertionError> {
         pod should haveStatus(havePhase("Pending"))
      }
   }

   "haveSpec fails when spec is null" {
      val bare = PodBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .build()
      val error = shouldThrow<AssertionError> {
         bare should haveSpec(haveContainerImage("app:1.0"))
      }
      error.message shouldContain "has a null spec"
   }

   "haveSpec fails when the resource has no spec accessor" {
      val configMap = ConfigMapBuilder()
         .withNewMetadata()
         .withName("app")
         .endMetadata()
         .build()
      val error = shouldThrow<AssertionError> {
         configMap should haveSpec(Matcher<String> { MatcherResult(true, { "" }, { "" }) })
      }
      error.message shouldContain "does not expose a getSpec() accessor"
   }
})

private fun haveContainerImage(image: String): Matcher<PodSpec> = Matcher { spec ->
   val actualImage = spec.containers.firstOrNull()?.image
   MatcherResult(
      actualImage == image,
      { "container image should be $image but was $actualImage" },
      { "container image should not be $image" },
   )
}

private fun havePhase(phase: String): Matcher<io.fabric8.kubernetes.api.model.PodStatus> = Matcher { status ->
   val actualPhase = status.phase
   MatcherResult(
      actualPhase == phase,
      { "phase should be $phase but was $actualPhase" },
      { "phase should not be $phase" },
   )
}
