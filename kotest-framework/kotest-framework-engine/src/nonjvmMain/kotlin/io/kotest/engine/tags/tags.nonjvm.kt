package io.kotest.engine.tags

import io.kotest.common.reflection.IncludingAnnotations
import io.kotest.common.reflection.IncludingSuperclasses
import io.kotest.core.NamedTag
import io.kotest.core.Tag
import io.kotest.core.annotation.Tags
import io.kotest.engine.spec.specAnnotations
import kotlin.reflect.KClass

/**
 * Returns the tags specified on the given class from the @[Tags] annotation if present, and on its
 * supertypes if [tagInheritance] is set. These are captured at compile time by the Kotest symbol processor.
 */
actual fun KClass<*>.tags(tagInheritance: Boolean): Set<Tag> {
   val parameters = setOf(IncludingAnnotations) + if (tagInheritance) setOf(IncludingSuperclasses) else emptySet()
   return specAnnotations(parameters)
      .filterIsInstance<Tags>()
      .flatMap { tags -> tags.values.map { NamedTag(it) } }
      .toSet()
}
