package io.kotest.core.spec

// retained at runtime so the engine can read it via reflection
@Retention(AnnotationRetention.RUNTIME)
actual annotation class Order actual constructor(actual val value: Int)
