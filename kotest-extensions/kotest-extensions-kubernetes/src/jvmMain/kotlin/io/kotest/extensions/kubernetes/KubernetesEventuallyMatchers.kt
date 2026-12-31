package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.HasMetadata
import io.fabric8.kubernetes.client.dsl.Resource
import io.kotest.matchers.Matcher
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

internal val defaultEventuallyTimeout: Duration = 1.minutes
internal val defaultEventuallyInterval: Duration = 100.milliseconds

/**
 * Repeatedly fetches the live resource from the cluster until it satisfies [matcher],
 * then returns the matching live resource.
 *
 * Useful to wait until an operator has converged a resource to its desired state:
 *
 * ```
 * client.resource(configMap).shouldEventually(haveNoDiffTo(expected, ignoreGeneratedFields()))
 * ```
 *
 * Fails with the last mismatch reason if the live resource does not satisfy [matcher]
 * within [timeout]. A missing live resource keeps the poll running until the timeout.
 */
fun <T : HasMetadata> Resource<T>.shouldEventually(
   matcher: Matcher<T>,
   timeout: Duration = defaultEventuallyTimeout,
   interval: Duration = defaultEventuallyInterval,
): T = pollUntil(timeout, interval) {
   val live = get()
   if (live == null) {
      PollAttempt.Retry("live resource not found")
   } else {
      val result = matcher.test(live)
      if (result.passed()) PollAttempt.Matched(live) else PollAttempt.Retry(result.failureMessage())
   }
}

/**
 * Repeatedly fetches the live resource from the cluster until it stops satisfying [matcher]
 * (or no longer exists), then returns the live resource, which may be null.
 *
 * ```
 * client.resource(pod).shouldEventuallyNot(haveStatus(havePhase("Running")))
 * ```
 *
 * Fails with the last mismatch reason if the live resource still satisfies [matcher]
 * when [timeout] has elapsed.
 */
fun <T : HasMetadata> Resource<T>.shouldEventuallyNot(
   matcher: Matcher<T>,
   timeout: Duration = defaultEventuallyTimeout,
   interval: Duration = defaultEventuallyInterval,
): T? = pollUntil(timeout, interval) {
   val live = get()
   if (live == null) {
      PollAttempt.Matched(null)
   } else {
      val result = matcher.test(live)
      if (result.passed()) PollAttempt.Retry(result.failureMessage()) else PollAttempt.Matched(live)
   }
}

private sealed interface PollAttempt<out T> {
   data class Matched<T>(val value: T) : PollAttempt<T>
   data class Retry(val reason: String) : PollAttempt<Nothing>
}

private fun <T> pollUntil(
   timeout: Duration,
   interval: Duration,
   check: () -> PollAttempt<T>,
): T {
   val start = TimeSource.Monotonic.markNow()
   var lastReason = "no attempt was made"
   while (true) {
      when (val attempt = check()) {
         is PollAttempt.Matched -> return attempt.value
         is PollAttempt.Retry -> lastReason = attempt.reason
      }
      val remaining = timeout - start.elapsedNow()
      if (remaining <= Duration.ZERO) {
         throw AssertionError(
            "Live resource did not converge within ${timeout.inWholeSeconds}s. Last reason: $lastReason"
         )
      }
      Thread.sleep(minOf(interval, remaining).inWholeMilliseconds)
   }
}
