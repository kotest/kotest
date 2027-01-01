package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.ConfigMap
import io.fabric8.kubernetes.api.model.ConfigMapBuilder
import io.fabric8.kubernetes.client.Watch
import io.fabric8.kubernetes.client.Watcher
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.Matcher
import io.kotest.matchers.MatcherResult
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.milliseconds
import kotlin.concurrent.thread

class WatchMatchersTest : FreeSpec({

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

   fun fakeWatch(startWatching: (Watcher<ConfigMap>) -> Unit): (Watcher<ConfigMap>) -> Watch =
      { watcher ->
         startWatching(watcher)
         Watch { }
      }

   "returns the resource of a matching watch event" {
      val watcherBox = Array<Watcher<ConfigMap>?>(1) { null }
      val factory = fakeWatch { watcher -> watcherBox[0] = watcher }
      thread {
         Thread.sleep(100)
         watcherBox[0]?.eventReceived(Watcher.Action.ADDED, configMap("added"))
         watcherBox[0]?.eventReceived(Watcher.Action.MODIFIED, configMap("modified"))
      }

      val resource = awaitWatchEvent(
         Watcher.Action.MODIFIED,
         timeout = 5000.milliseconds,
         startWatch = factory,
      )
      resource.data?.get("key") shouldBe "modified"
   }

   "filters events by resource matcher" {
      val watcherBox = Array<Watcher<ConfigMap>?>(1) { null }
      val factory = fakeWatch { watcher -> watcherBox[0] = watcher }
      thread {
         Thread.sleep(100)
         watcherBox[0]?.eventReceived(Watcher.Action.MODIFIED, configMap("irrelevant"))
         watcherBox[0]?.eventReceived(Watcher.Action.MODIFIED, configMap("relevant"))
      }

      val resource = awaitWatchEvent(
         Watcher.Action.MODIFIED,
         haveData("relevant"),
         timeout = 5000.milliseconds,
         startWatch = factory,
      )
      resource.data?.get("key") shouldBe "relevant"
   }

   "fails listing received event types when nothing matches" {
      val watcherBox = Array<Watcher<ConfigMap>?>(1) { null }
      val factory = fakeWatch { watcher -> watcherBox[0] = watcher }
      thread {
         Thread.sleep(100)
         watcherBox[0]?.eventReceived(Watcher.Action.ADDED, configMap("added"))
      }

      val error = shouldThrow<AssertionError> {
         awaitWatchEvent(
            Watcher.Action.DELETED,
            timeout = 300.milliseconds,
            startWatch = factory,
         )
      }
      error.message shouldContain "No watch event of type DELETED"
      error.message shouldContain "ADDED"
   }

   "closes the watch when the event is received" {
      var closed = false
      val factory: (Watcher<ConfigMap>) -> Watch = { watcher ->
         watcher.eventReceived(Watcher.Action.ADDED, configMap("immediate"))
         Watch { closed = true }
      }

      awaitWatchEvent(Watcher.Action.ADDED, timeout = 5000.milliseconds, startWatch = factory)
      closed shouldBe true
   }

   "closes the watch on timeout" {
      var closed = false
      val factory: (Watcher<ConfigMap>) -> Watch = { Watch { closed = true } }

      shouldThrow<AssertionError> {
         awaitWatchEvent(
            Watcher.Action.DELETED,
            timeout = 300.milliseconds,
            startWatch = factory,
         )
      }
      closed shouldBe true
   }
})
