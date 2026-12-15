package io.kotest.core.annotation

import io.kotest.common.Platform
import kotlin.reflect.KClass

// not retained at runtime, as these platforms cannot read annotations at runtime; the Kotest symbol
// processor reads them at compile time instead, and RUNTIME retention would trigger a compiler warning on JS
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class Ignored actual constructor(actual val reason: String = "")

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class EnabledIf actual constructor(actual val condition: KClass<out Condition>)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class DisabledIf actual constructor(actual val condition: KClass<out Condition>)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class RequiresPlatform actual constructor(vararg actual val values: Platform)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class Tags actual constructor(vararg actual val values: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class RequiresTag actual constructor(vararg actual val values: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class Isolate

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class Parallel

@Target(AnnotationTarget.CLASS)
@Deprecated("This annotation has been deprecated and replaced with Isolate. Deprecated in 6.0.", ReplaceWith("io.kotest.core.annotation.Isolate"))
@Retention(AnnotationRetention.BINARY)
actual annotation class DoNotParallelize

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class DisplayName actual constructor(actual val name: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class DoNotDiscover
