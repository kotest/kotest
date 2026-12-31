package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.ConfigMap
import io.fabric8.kubernetes.api.model.ConfigMapBuilder
import io.fabric8.kubernetes.client.dsl.Resource
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import kotlin.time.Duration.Companion.milliseconds

class EventuallyMatchersTest : FreeSpec({

   fun configMap(data: String): ConfigMap = ConfigMapBuilder()
      .withNewMetadata()
      .withName("app")
      .endMetadata()
      .addToData("key", data)
      .build()

   fun haveData(expected: String): Matcher<ConfigMap> = Matcher { value ->
      val actual = value.data?.get("key")
      MatcherResult(
         actual == expected,
         { "data.key should be $expected but was $actual" },
         { "data.key should not be $expected" },
      )
   }

   "shouldEventually passes once the live resource matches" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returnsMany listOf(null, configMap("stale"), configMap("desired"))

      resource.shouldEventually(
         haveData("desired"),
         timeout = 2000.milliseconds,
         interval = 10.milliseconds,
      ).data?.get("key") shouldBe "desired"
   }

   "shouldEventually fails with the last mismatch reason" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returns configMap("stale")

      val error = shouldThrow<AssertionError> {
         resource.shouldEventually(
            haveData("desired"),
            timeout = 300.milliseconds,
            interval = 50.milliseconds,
         )
      }
      error.message shouldContain "did not converge"
      error.message shouldContain "data.key should be desired but was stale"
   }

   "shouldEventually passes when the resource is initially missing" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returnsMany listOf(null, configMap("desired"))

      resource.shouldEventually(
         haveData("desired"),
         timeout = 2000.milliseconds,
         interval = 10.milliseconds,
      )
   }

   "shouldEventuallyNot passes when the resource stops matching" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returnsMany listOf(configMap("running"), configMap("terminated"))

      resource.shouldEventuallyNot(
         haveData("running"),
         timeout = 2000.milliseconds,
         interval = 10.milliseconds,
      )?.data?.get("key") shouldBe "terminated"
   }

   "shouldEventuallyNot passes when the resource is gone" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returnsMany listOf(configMap("running"), null)

      resource.shouldEventuallyNot(
         haveData("running"),
         timeout = 2000.milliseconds,
         interval = 10.milliseconds,
      ) shouldBe null
   }

   "shouldEventuallyNot fails while the resource keeps matching" {
      val resource = mockk<Resource<ConfigMap>>()
      every { resource.get() } returns configMap("running")

      shouldThrow<AssertionError> {
         resource.shouldEventuallyNot(
            haveData("running"),
            timeout = 300.milliseconds,
            interval = 50.milliseconds,
         )
      }
   }
})
