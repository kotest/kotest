package io.kotest.matchers.date

import io.kotest.matchers.MatcherResult
import java.time.DateTimeException
import java.time.temporal.Temporal
import kotlin.time.Duration
import kotlin.time.toJavaDuration

infix fun Duration.and(other: Duration): Duration = this + other

internal fun dateTimeToleranceResult(
   value: Temporal,
   expected: Temporal,
   tolerance: Duration,
   difference: java.time.Duration
): MatcherResult {
   val limit = tolerance.absoluteValue.toJavaDuration()

   fun bounds(prefix: String): String {
      if (tolerance.isInfinite()) return ""
      return try {
         " ($prefix${expected.minus(limit)} and ${expected.plus(limit)})"
      } catch (_: DateTimeException) {
         // One of the bounds falls outside the representable date range.
         ""
      }
   }

   return MatcherResult(
      difference.abs() <= limit,
      { "$value should be equal to $expected with tolerance $tolerance${bounds("between ")}" },
      { "$value should not be equal to $expected with tolerance $tolerance${bounds("not between ")}" }
   )
}
