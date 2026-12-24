package io.kotest.core.extensions

import kotlin.reflect.KClass

// not retained at runtime, as these platforms cannot read annotations at runtime; the Kotest symbol
// processor reads it at compile time instead, and RUNTIME retention would trigger a compiler warning on JS
@Repeatable
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class ApplyExtension actual constructor(vararg actual val extensions: KClass<out Extension>)
