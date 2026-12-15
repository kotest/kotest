package io.kotest.core.annotation

/**
 * Attach to a [io.kotest.core.spec.Spec], and that spec won't be instantiated or executed.
 */
// @Inherited TODO Not supported by Kotlin yet https://youtrack.jetbrains.com/issue/KT-22265
@Target(AnnotationTarget.CLASS)
expect annotation class Ignored(val reason: String = "")
