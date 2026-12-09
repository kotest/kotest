package io.kotest.engine.listener

// stack frames are not available here, so only the suppressed exceptions and causes are printed
actual fun printlnStackTrace(error: Throwable, padding: Int) {
   printlnThrowableTree(error, padding) { emptyList() }
}
