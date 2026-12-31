package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.HasMetadata
import io.fabric8.kubernetes.client.Watch
import io.fabric8.kubernetes.client.Watcher
import io.fabric8.kubernetes.client.WatcherException
import io.kotest.matchers.Matcher
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/**
 * Starts a watch with [startWatch] and waits until an event of the given [action] is
 * received, then returns the resource carried by that event.
 *
 * ```
 * awaitWatchEvent(Watcher.Action.MODIFIED, 30.seconds) { watcher ->
 *    client.pods().inNamespace(namespace.name).watch(watcher)
 * }
 * ```
 *
 * The watch is always closed before this function returns. Fails with the list of
 * received event types if no matching event arrives within [timeout].
 */
fun <T : HasMetadata> awaitWatchEvent(
   action: Watcher.Action,
   timeout: Duration = 1.minutes,
   startWatch: (Watcher<T>) -> Watch,
): T = awaitWatchEventInternal(action, null, timeout, startWatch)

/**
 * Starts a watch with [startWatch] and waits until an event of the given [action] is
 * received whose resource satisfies [resourceMatcher], then returns that resource.
 *
 * ```
 * awaitWatchEvent(Watcher.Action.MODIFIED, haveStatus(havePhase("Running")), 30.seconds) { watcher ->
 *    client.pods().inNamespace(namespace.name).watch(watcher)
 * }
 * ```
 *
 * The watch is always closed before this function returns. Fails with the list of
 * received event types if no matching event arrives within [timeout].
 */
fun <T : HasMetadata> awaitWatchEvent(
   action: Watcher.Action,
   resourceMatcher: Matcher<T>,
   timeout: Duration = 1.minutes,
   startWatch: (Watcher<T>) -> Watch,
): T = awaitWatchEventInternal(action, resourceMatcher, timeout, startWatch)

private fun <T : HasMetadata> awaitWatchEventInternal(
   action: Watcher.Action,
   resourceMatcher: Matcher<T>?,
   timeout: Duration,
   startWatch: (Watcher<T>) -> Watch,
): T {
   val watcher = RecordingWatcher<T>()
   val watch = startWatch(watcher)
   val start = TimeSource.Monotonic.markNow()
   try {
      while (true) {
         val matched = watcher.events
            .filter { it.action == action }
            .firstOrNull { resourceMatcher == null || resourceMatcher.test(it.resource).passed() }
         if (matched != null) return matched.resource
         val remaining = timeout - start.elapsedNow()
         if (remaining <= Duration.ZERO) {
            throw AssertionError(
               "No watch event of type $action received within ${timeout.inWholeSeconds}s. " +
                  "Received event types: [${watcher.events.joinToString { it.action.name }}]"
            )
         }
         Thread.sleep(minOf(defaultEventuallyInterval, remaining).inWholeMilliseconds)
      }
   } finally {
      watch.close()
   }
}

private class RecordingWatcher<T> : Watcher<T> {

   data class RecordedEvent<T>(val action: Watcher.Action, val resource: T)

   private val received = ConcurrentLinkedQueue<RecordedEvent<T>>()

   val events: List<RecordedEvent<T>>
      get() = received.toList()

   override fun eventReceived(action: Watcher.Action, resource: T) {
      received.add(RecordedEvent(action, resource))
   }

   override fun onClose(cause: WatcherException?) {
   }
}
