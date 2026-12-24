package io.kotest.engine.tags

import io.kotest.core.NamedTag
import io.kotest.core.Tag
import io.kotest.core.annotation.Tags
import io.kotest.common.reflection.IncludingAnnotations
import io.kotest.common.reflection.IncludingSuperclasses
import io.kotest.common.reflection.reflection
import io.kotest.engine.spec.CapturedAnnotations
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.full.declaredMemberProperties

// tags() is called on every test/container enabled-check and every display-name format, i.e. once
// per test case. But a spec (class) tag will not change cross tests within it, hence the cache.
// Only the tags found via reflection are cached: annotations captured for the class (see CapturedAnnotations)
// may be registered after the first lookup, so they are added on each call.
private val tagsCache = ConcurrentHashMap<Pair<KClass<*>, Boolean>, Set<Tag>>()

/**
 * Returns the tags specified on the given class (and all it's supertypes) from the @[Tags] annotation if present.
 */
actual fun KClass<*>.tags(tagInheritance: Boolean): Set<Tag> {
   val meta = setOf(IncludingAnnotations) + if (tagInheritance) setOf(IncludingSuperclasses) else emptySet()
   val reflected = tagsCache.getOrPut(this to tagInheritance) { tagsOf(reflection.annotations(this, meta)) }
   val captured = CapturedAnnotations.annotations(this, meta).orEmpty()
   return if (captured.isEmpty()) reflected else reflected + tagsOf(captured)
}

private fun tagsOf(annotations: List<Annotation>): Set<Tag> {
   val tags = annotations.flatMap { a ->
      if (a is Tags) {
         a.values.map { NamedTag(it) }
      } else {
         a.annotationClass
            .declaredMemberProperties
            .map { it.call(a) }
            .filterIsInstance<Tags>()
            .flatMap { tags -> tags.values.map { NamedTag(it) } }
      }
   }
   return tags.toSet()
}
