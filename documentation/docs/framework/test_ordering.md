---
title: Test Ordering
slug: test-ordering.html
---

When defining multiple tests in a Spec, there's a certain order to how Kotest will execute them.

By default, a **sequential** order is used (order that the tests are defined in the file), but it's also possible to
configure them to be executed in a **random** order or **lexicographic** order.

This setting can be configured in either each `Spec` individually (if you wish fine-grained control) or
in [ProjectConfig](project_config.md) by overriding the `testCaseOrder` function (if you wish for project wide defaults).
If both exist, the `Spec`'s configuration will have priority.


:::note
Nested tests will always run in sequential order regardless of test ordering setting.
:::


### Sequential Ordering

Root tests are dispatched in the order they are defined in the spec file.


```kotlin
class SequentialSpec : FreeSpec() {

    override fun testCaseOrder(): TestCaseOrder? = TestCaseOrder.Sequential

    init {
      "foo" {
        // I run first as I'm defined first
      }

      "bar" {
        // I run second as I'm defined second
      }
    }
}
```


### Random Ordering

Root tests are dispatched in a random order.


```kotlin
class RandomSpec : FreeSpec() {

    override fun testCaseOrder(): TestCaseOrder? = TestCaseOrder.Random

    init {
      "foo" {
        // This test may run first or second
      }

      "bar" {
        // This test may run first or second
      }
    }
}
```

#### Repeating a random order

Since Kotest 6.3, the random order is derived from a seed. At the end of a run in which any spec used random ordering,
Kotest prints the seed it used:

```
Kotest: root tests of specs using TestCaseOrder.Random were shuffled using seed 8073472385310485221. ...
```

To repeat that order, for example to reproduce a failure that only happens when tests run in a particular order, set
`randomOrderSeed` in [project config](project_config.md):

```kotlin
class MyConfig : AbstractProjectConfig() {
  override val randomOrderSeed = 8073472385310485221L
}
```

On the JVM you can also set the `kotest.framework.random.order.seed` system property on the test task, or the
`kotest_framework_random_order_seed` environment variable, without changing project config:

```kotlin
tasks.withType<Test>().configureEach {
  systemProperty("kotest.framework.random.order.seed", "8073472385310485221")
}
```

If no seed is set, a new seed is chosen for each run.

Each spec's order is derived from the seed and the spec's fully qualified class name, so the order of one spec does not
change when other specs are added or removed, or when specs run [concurrently](concurrency6.0.md). The same seed is also
used to order specs when `specExecutionOrder` is `Random` (see [spec ordering](spec_ordering.md#random-seed)).

Before 6.3, `randomOrderSeed` only affected spec ordering, and random test ordering could not be repeated.


### Lexicographic Ordering

Root tests are dispatched in a lexicographic order.


```kotlin
class LexicographicSpec : FreeSpec() {

    override fun testCaseOrder(): TestCaseOrder? = TestCaseOrder.Lexicographic

    init {
      "foo" {
        // I run second as bar < foo
      }

      "bar" {
        // I run first as bar < foo
      }
    }
}
```

