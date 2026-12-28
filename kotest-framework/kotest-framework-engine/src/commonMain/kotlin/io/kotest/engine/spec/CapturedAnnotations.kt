package io.kotest.engine.spec

import io.kotest.common.reflection.AnnotationSearchParameter
import io.kotest.common.reflection.IncludingAnnotations
import io.kotest.common.reflection.IncludingSuperclasses
import io.kotest.common.reflection.instantiations
import io.kotest.common.reflection.reflection
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.reflect.KClass

/**
 * Spec annotations captured at compile time by the Kotest symbol processor, for platforms that cannot
 * read annotations at runtime (JS, Wasm and Native).
 *
 * The generated code passes them to [io.kotest.core.spec.SpecRef.Function], which registers them here,
 * keyed by the spec class. The engine reads spec annotations through [specAnnotation], which uses
 * these as well as reflection.
 *
 * Captured annotations already include meta-annotations, ie annotations found on the spec's annotations,
 * the same as [IncludingAnnotations] on the JVM.
 *
 * The processor also captures factories for the classes referenced by annotations that the engine
 * instantiates, such as the condition of [io.kotest.core.annotation.EnabledIf], since there is no
 * reflective instantiation on those platforms. See [newInstance].
 *
 * Entries are only ever added, and for a given class they are always the same, so registering
 * a class again, eg from another engine run in the same process, is harmless. *
 * TODO Kotest 7: this is global state keyed by class because several public APIs only pass a [KClass] where
 *  spec annotations are read, eg `KClass<*>.tags()` and `DisplayNameFormatter.format(KClass)`. Passing the
 *  [io.kotest.core.spec.SpecRef] (or the captured annotations) through those APIs instead would let
 *  `SpecRef.Function` carry its annotations and remove this registry, but changes their signatures.
 */
@OptIn(ExperimentalAtomicApi::class)
internal object CapturedAnnotations {

   private class Entry(val declared: List<Annotation>, val inherited: List<Annotation>)

   private val entries = AtomicReference(emptyMap<KClass<*>, Entry>())
   private val factories = AtomicReference(emptyMap<KClass<*>, () -> Any>())

   fun register(
      kclass: KClass<*>,
      declared: List<Annotation>,
      inherited: List<Annotation>,
      factories: Map<KClass<*>, () -> Any>,
   ) {
      update(entries) { it + (kclass to Entry(declared, inherited)) }
      if (factories.isNotEmpty()) update(this.factories) { it + factories }
   }

   /**
    * Returns the captured annotations for [kclass], or null if none were captured for it.
    */
   fun annotations(kclass: KClass<*>, parameters: Set<AnnotationSearchParameter>): List<Annotation>? {
      val entry = entries.load()[kclass] ?: return null
      return if (parameters.contains(IncludingSuperclasses)) entry.declared + entry.inherited else entry.declared
   }

   fun factory(kclass: KClass<*>): (() -> Any)? = factories.load()[kclass]

   private tailrec fun <T> update(ref: AtomicReference<T>, transform: (T) -> T) {
      val current = ref.load()
      if (!ref.compareAndSet(current, transform(current))) update(ref, transform)
   }
}

/**
 * Returns the annotations on this spec class: the ones captured at compile time (see [CapturedAnnotations]),
 * followed by the ones found via reflection. Reflection only finds annotations on the JVM, and there captured
 * annotations, eg passed to a hand-built [io.kotest.core.spec.SpecRef.Function], must not hide the real ones.
 */
internal fun KClass<*>.specAnnotations(parameters: Set<AnnotationSearchParameter>): List<Annotation> =
   CapturedAnnotations.annotations(this, parameters).orEmpty() + reflection.annotations(this, parameters)

/**
 * Returns the first annotation of type [T] on this spec class, or null if there is none.
 * Unlike reflection alone, this also works on JS, Wasm and Native, see [CapturedAnnotations].
 */
internal inline fun <reified T : Annotation> KClass<*>.specAnnotation(
   vararg parameters: AnnotationSearchParameter = arrayOf(IncludingAnnotations)
): T? = specAnnotations(parameters.toSet()).filterIsInstance<T>().firstOrNull()

internal inline fun <reified T : Annotation> KClass<*>.hasSpecAnnotation(
   vararg parameters: AnnotationSearchParameter = arrayOf(IncludingAnnotations)
): Boolean = specAnnotation<T>(*parameters) != null

/**
 * Creates an instance of [kclass], which was referenced by a spec annotation, using the factory
 * captured at compile time if there is one (see [CapturedAnnotations]), and otherwise reflection.
 */
internal fun <T : Any> newInstance(kclass: KClass<T>): T {
   @Suppress("UNCHECKED_CAST")
   return CapturedAnnotations.factory(kclass)?.invoke() as T?
      ?: instantiations.newInstanceNoArgConstructorOrObjectInstance(kclass)
}
