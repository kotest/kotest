package io.kotest.core.annotation

import io.kotest.common.Platform
import kotlin.reflect.KClass

// retained at runtime so the engine can read these via reflection
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class Ignored actual constructor(actual val reason: String = "")

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class EnabledIf actual constructor(actual val condition: KClass<out Condition>)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class DisabledIf actual constructor(actual val condition: KClass<out Condition>)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class RequiresPlatform actual constructor(vararg actual val values: Platform)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class Tags actual constructor(vararg actual val values: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class RequiresTag actual constructor(vararg actual val values: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class Isolate

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class Parallel

@Target(AnnotationTarget.CLASS)
@Deprecated("This annotation has been deprecated and replaced with Isolate. Deprecated in 6.0.", ReplaceWith("io.kotest.core.annotation.Isolate"))
@Retention(AnnotationRetention.RUNTIME)
actual annotation class DoNotParallelize

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class DisplayName actual constructor(actual val name: String)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class DoNotDiscover
