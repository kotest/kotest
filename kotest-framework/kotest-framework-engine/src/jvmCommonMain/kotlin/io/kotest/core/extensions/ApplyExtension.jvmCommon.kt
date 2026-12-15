package io.kotest.core.extensions

import kotlin.reflect.KClass

// retained at runtime so the engine can read it via reflection
@Repeatable
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class ApplyExtension actual constructor(vararg actual val extensions: KClass<out Extension>)
