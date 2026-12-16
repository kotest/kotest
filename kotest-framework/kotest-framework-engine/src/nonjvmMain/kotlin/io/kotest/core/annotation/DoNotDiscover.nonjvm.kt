package io.kotest.core.annotation

// not retained at runtime, as these platforms cannot read annotations at runtime; the Kotest symbol
// processor reads it at compile time instead, and RUNTIME retention would trigger a compiler warning on JS
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
actual annotation class DoNotDiscover
