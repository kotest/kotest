package io.kotest.core.spec

// not retained at runtime, as these platforms cannot read annotations at runtime; the Kotest symbol
// processor reads it at compile time instead, and RUNTIME retention would trigger a compiler warning on JS
@Retention(AnnotationRetention.BINARY)
actual annotation class Order actual constructor(actual val value: Int)
