package io.kotest.core.annotation

/**
 * Note: This name must be globally unique. Two specs, even in different packages,
 * cannot share the same name, so if `@DisplayName` is used, developers must ensure it does not
 * clash with another spec.
 */
@Target(AnnotationTarget.CLASS)
expect annotation class DisplayName(val name: String)
