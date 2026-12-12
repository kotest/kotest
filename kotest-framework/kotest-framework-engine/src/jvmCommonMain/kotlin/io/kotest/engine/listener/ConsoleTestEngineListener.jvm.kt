package io.kotest.engine.listener

actual fun printlnStackTrace(error: Throwable, padding: Int) {
   printlnThrowableTree(
      error,
      padding,
      unwrap = ::unwrapRecoveredCopy,
      frames = { throwable -> throwable.stackTrace.orEmpty().map { it.toString() } },
   )
}

/**
 * With stack trace recovery enabled (debug mode, or assertions enabled as in Gradle's test task),
 * kotlinx.coroutines rethrows a copy of an exception whose cause is the original, and whose trace
 * has artificial `_COROUTINE` frames. The original has the same message and the frames where it was
 * thrown, so it is printed in place of the copy. This is the check kotlinx.coroutines itself uses to
 * unwrap a recovered exception, and like it, only one level is unwrapped, so a cycle of copies is still
 * caught by the circular reference check.
 */
private fun unwrapRecoveredCopy(error: Throwable): Throwable {
   val cause = error.cause ?: return error
   val recovered = cause.javaClass == error.javaClass &&
      error.stackTrace.orEmpty().any { it.className.startsWith("_COROUTINE") }
   return if (recovered) cause else error
}
