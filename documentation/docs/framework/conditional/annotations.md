---
id: annotations
title: Conditional tests with annotations
slug: spec-annotations-conditional-evaluation.html
sidebar_label: Spec Annotations
---


If we wish to completely disable a Spec and all tests included in the spec, we can do this using annotations.

An advantage to this approach, instead of disabling each test one by one, is that the spec will not be instantiated.
If a spec has expensive resource setup/teardown, then that time can be avoided by this approach.


:::note[JVM Only]
These annotations are only available for specs executing on the JVM.
:::


## @Ignored

If we wish to simply disable a spec completely, then we can use the `@Ignored` annotation.

```kotlin
@Ignored
class IgnoredSpec : FunSpec() {
  init {
    error("boom") // spec will not be created, so this error will not happen
  }
}
```

## @EnabledIf

If we want to enable a spec dependent on the execution of a function, then we can use `@EnabledIf`.

This annotation accepts a class that implements `Condition`, and that class is instantiated and invoked
to determine if a spec is enabled. Note that implementations must have a zero args constructor.

For example, we may wish to only execute a spec when running on a Linux machine.
We will use the system property `os.name` to determine if we are running on Linux.

```kotlin
class LinuxOnlyCondition : Condition {
  override fun evaluate(kclass: KClass<out Spec>): Boolean {
    val os = System.getProperty("os.name") ?: return false
    return os.lowercase().contains("linux")
  }
}
```

Then we can apply this condition to one or more specs:

```kotlin
@EnabledIf(LinuxOnlyCondition::class)
class MyLinuxTests : FunSpec() {
  // tests here
}

@EnabledIf(LinuxOnlyCondition::class)
class MyWindowsTests : DescribeSpec() {
  // tests here
}
```

## @DisabledIf

The opposite of `@EnabledIf`. Any spec annotated with `@DisabledIf` will be disabled if the condition
applied to that annotation evaluates to `true`.

For example, we may wish to disable a particular spec when running on a CI server.
We will use the presence of an env variable `CI` to determine if we are running on a CI server.

```kotlin
class CIServerCondition : Condition {
  override fun evaluate(kclass: KClass<out Spec>): Boolean = System.getenv("CI") != null
}
```

Then we can apply this condition to one or more specs:

```kotlin
@DisabledIf(CIServerCondition::class)
class SkipOnCiSpec : FunSpec() {
  // tests here
}
```

## @DoNotDiscover

Some specs should not run as part of a normal test run, but still need to be runnable on demand. Expensive
integration tests that need credentials or external services are a typical example: you don't want them
to run on every `./gradlew test`, but you do want to run them before a release.

Any spec annotated with `@DoNotDiscover` is skipped (and not instantiated) unless it is selected
explicitly by its fully qualified class name.

```kotlin
@DoNotDiscover
class HeavyIntegrationSpec : FunSpec() {
  init {
    test("talks to the real service") {
      // ...
    }
  }
}
```

```bash
./gradlew test                                                        # HeavyIntegrationSpec is skipped
./gradlew test --tests 'com.example.HeavyIntegrationSpec'             # HeavyIntegrationSpec runs
./gradlew test --tests 'com.example.HeavyIntegrationSpec.some test'   # a single test in it runs
```

The spec is also selected explicitly when:

* its fully qualified name is passed via the `KOTEST_INCLUDE_PATTERN` env variable,
* it, or a test inside it, is run from IntelliJ, either with the Kotest plugin, via Gradle, or as a single class
  with IntelliJ's own JUnit runner,
* a failed test inside it is re-run (eg IntelliJ's "Rerun Failed Tests" or the Gradle test-retry plugin).

Package and wildcard patterns, such as `--tests 'com.example.*'`, and simple class names, such as
`--tests HeavyIntegrationSpec`, do not count as explicit selection, so the spec stays skipped. The same applies
to running a whole package or module from IntelliJ.

Unlike the other annotations on this page, `@DoNotDiscover` also works on JS, Wasm and Native. There, it is
picked up at compile time by the Kotest symbol processor, which the Kotest Gradle plugin sets up.

:::note
Runners that only pass the class to run, without saying that it was chosen explicitly, cannot select a
`@DoNotDiscover` spec. This includes Maven Surefire's `-Dtest=...` and single-class runs from IDEs other than
IntelliJ. Set `KOTEST_TEST_ENABLED_OVERRIDE=true` to force it to run in those cases.
:::

This annotation is inspired by ScalaTest's
[`@DoNotDiscover`](https://www.scalatest.org/scaladoc/3.2.19/org/scalatest/DoNotDiscover.html).

:::note
`@DoNotDiscover` was added in Kotest 6.3.
:::
