package io.kotest.core.annotation

/**
 * Attach to a [io.kotest.core.spec.Spec] to exclude it from normal test runs. The spec is only
 * executed when it is selected explicitly by its fully qualified class name, for example:
 *
 * - `./gradlew test --tests 'com.example.HeavyIntegrationSpec'`
 * - `./gradlew test --tests 'com.example.HeavyIntegrationSpec.some test'`
 * - running the spec, or a test inside it, from IntelliJ
 *
 * Selecting a spec through a wildcard or package pattern (eg `--tests 'com.example.*'`) does not count
 * as an explicit selection, so the spec stays excluded.
 *
 * This is useful for expensive integration tests that need credentials or external services, which should
 * not run as part of `./gradlew test` but should still be runnable on demand (eg before a release).
 *
 * When not selected, the spec is not instantiated and is reported as skipped.
 *
 * Inspired by ScalaTest's [DoNotDiscover](https://www.scalatest.org/scaladoc/3.2.19/org/scalatest/DoNotDiscover.html).
 *
 * On the JVM the annotation is read via reflection. On JS, Wasm and Native it is captured at compile time
 * by the Kotest symbol processor (KSP), which is set up by the Kotest Gradle plugin. It is retained at runtime
 * only on the JVM, as other platforms cannot read annotations at runtime.
 */
// @Inherited TODO Not supported by Kotlin yet https://youtrack.jetbrains.com/issue/KT-22265
@Target(AnnotationTarget.CLASS)
expect annotation class DoNotDiscover()
