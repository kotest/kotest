package io.kotest.core.annotation

// retained at runtime so the engine can read it via reflection
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
actual annotation class DoNotDiscover
