@file:Suppress("DEPRECATION")

package io.kotest.engine.concurrency

import io.kotest.common.reflection.IncludingAnnotations
import io.kotest.common.reflection.IncludingSuperclasses
import io.kotest.core.annotation.DoNotParallelize
import io.kotest.core.annotation.Isolate
import io.kotest.core.annotation.Parallel
import io.kotest.engine.spec.hasSpecAnnotation
import kotlin.reflect.KClass

/**
 * Returns true if this class is annotated with either of the annotations used to indicate
 * this spec should not run concurrently regardless of config.
 *
 * Those annotations are [DoNotParallelize] and [Isolate].
 */
internal fun KClass<*>.isIsolate(): Boolean =
   hasSpecAnnotation<DoNotParallelize>(IncludingAnnotations, IncludingSuperclasses)
      || hasSpecAnnotation<Isolate>(IncludingAnnotations, IncludingSuperclasses)

/**
 * Returns true if this class is annotated with the annotation used to indicate
 * this spec should always run concurrently regardless of config.
 */
internal fun KClass<*>.isParallel() = hasSpecAnnotation<Parallel>(IncludingAnnotations, IncludingSuperclasses)
