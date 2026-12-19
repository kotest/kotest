package io.kotest.core.annotation

import io.kotest.core.spec.Spec
import kotlin.reflect.KClass

/**
 * Attach to a [io.kotest.core.spec.Spec], and the referenced [Condition] will be
 * instantiated and the [condition] function invoked. If this function returns true,
 * then the spec will be executed.
 *
 * Implementations of [Condition] must be objects or classes with a no-arg constructor. On the JVM they are
 * created via reflection. On JS, Wasm and Native the Kotest symbol processor generates the code that creates
 * them, so they must also be public, or internal and declared in the same source set as the spec.
 */
@Target(AnnotationTarget.CLASS)
expect annotation class EnabledIf(val condition: KClass<out Condition>)

/**
 * Attach to a [io.kotest.core.spec.Spec], and the referenced [Condition] will be
 * instantiated and the [condition] function invoked. If this function returns true,
 * then the spec will be skipped.
 *
 * Implementations of [Condition] must be objects or classes with a no-arg constructor. On the JVM they are
 * created via reflection. On JS, Wasm and Native the Kotest symbol processor generates the code that creates
 * them, so they must also be public, or internal and declared in the same source set as the spec.
 */
@Target(AnnotationTarget.CLASS)
expect annotation class DisabledIf(val condition: KClass<out Condition>)

@Deprecated("Use Condition instead. Deprecated since 6.0", ReplaceWith("Condition"))
typealias EnabledCondition = Condition

/**
 * A condition that can be used to enable or disable a spec.
 *
 * Implementations of [Condition] must be objects or classes with a no-arg constructor. On the JVM they are
 * created via reflection. On JS, Wasm and Native the Kotest symbol processor generates the code that creates
 * them, so they must also be public, or internal and declared in the same source set as the spec.
 */
fun interface Condition {
   fun evaluate(kclass: KClass<out Spec>): Boolean
}

class AlwaysTrueCondition : Condition {
   override fun evaluate(kclass: KClass<out Spec>): Boolean = true
}

class AlwaysFalseCondition : Condition {
   override fun evaluate(kclass: KClass<out Spec>): Boolean = false
}
