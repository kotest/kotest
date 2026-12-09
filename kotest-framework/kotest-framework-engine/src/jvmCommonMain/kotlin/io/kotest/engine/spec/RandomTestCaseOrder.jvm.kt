package io.kotest.engine.spec

internal actual fun Throwable.clearStackTrace() {
   stackTrace = emptyArray()
}
