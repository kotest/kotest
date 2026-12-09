---
id: seeds
title: Property Test Seeds
slug: property-test-seeds.html
sidebar_label: Seeds
---


When a property test is executed, the values are generated using a random source that is created from a seed value.
Since Kotest 6.3, every property test in a run derives its seed from one **global seed**, so that a single value
repeats the generated values of every property test in the run.

### Global and derived seeds

The global seed is `PropertyTesting.defaultSeed`, which can also be set with the `kotest.proptest.default.seed` system
property. If it is not set, Kotest generates one global seed per run.

Each property test then uses a **derived seed**: the global seed combined with the identity of the property test, which
is the full path of the test that runs it (spec, containers and test name) and its position among the property tests
in that test (the first `checkAll` in a test is `#0`, the second `#1`, and so on). As a result:

- property tests drawing from the same generators get different values, even with the same global seed;
- two `checkAll`s in one test get different values;
- the derived seed of a property test is the same on every platform;
- renaming or moving a test, or adding a property test before another in the same test, changes the values that
  property test generates.

Tests using the [permutations DSL](permutations.md#seeds) derive their seeds the same way, from the same generated
global seed, so one global seed repeats both.

A property test that runs outside a Kotest test, for example in a plain `runTest`, uses the global seed unchanged.

Property tests launched concurrently within one test, for example `async { checkAll(…) }`, take their positions in the
order they start, which may differ between runs, so their values may not repeat. Run them one after another, or set
their seeds in `PropTestConfig`, to repeat them.

:::note
Before 6.3, every property test used `PropertyTesting.defaultSeed` unchanged, so property tests drawing from the same
generators generated the same values. If you set `kotest.proptest.default.seed`, your property tests generate
different values after upgrading.
:::

### Repeating a failure

Whenever a property test fails, Kotest prints both seeds as part of the failure:

```
Repeat this test by using seed 6436421651478512418
Repeat every property test in this run by using global seed 8073472385310485221 (kotest.proptest.default.seed = 8073472385310485221)
```

To repeat the values of **this test**, set its seed in `PropTestConfig`, as shown below. To repeat the values of
**every property test in the run**, supply the global seed:

```kotlin
tasks.withType<Test>().configureEach {
  systemProperty("kotest.proptest.default.seed", "8073472385310485221")
}
```

Gradle runs tests in a separate JVM, so `-Dkotest.proptest.default.seed=…` on the Gradle command line does not reach
them. Set the system property on the test task as shown above, or set `PropertyTesting.defaultSeed` in code.

The global seed repeats each property test's values even when specs or tests run
[concurrently](../framework/concurrency6.0.md), because a derived seed does not depend on execution order. It does not
repeat the order in which concurrently running tests interleave, so a failure caused by state shared between concurrent
tests may not reproduce. To rule that out, run sequentially, with `specExecutionMode = SpecExecutionMode.Sequential` and
`testExecutionMode = TestExecutionMode.Sequential` in [project config](../framework/project_config.md).

The seeds are printed in the failure message. Gradle shows a failure's message on the console only with
`testLogging.exceptionFormat = TestExceptionFormat.FULL`. Otherwise, find it in the test report.

### Manually specifying the seed

To manually set the seed, pass an instance of `PropTestConfig` to your prop test methods. You might want to do this if
you find a test failure, and you want to ensure that those values continue to be executed in the future as a regression
test. A seed set in `PropTestConfig` is used as it is: it is not derived from the global seed, so the test keeps
generating the same values when it is renamed or moved.

For example:

```kotlin
class PropertyExample : FreeSpec({
  "String size" {
    forAll<String, String>(PropTestConfig(seed = 127305235)) { a, b ->
      (a + b).length == a.length + b.length
    }
  }
})
```

:::tip
Use the seed from the `Repeat this test by using seed …` line, not the global seed, to pin the values of a failed test.
:::

### Rerunning failed seeds

On the JVM, by default, when a property test fails, the global seed it derived its seed from is written to a file in
`~/.kotest/seeds/` (or `$XDG_CACHE_HOME/.kotest/seeds/` if `XDG_CACHE_HOME` is set). The file is named after the test's
full path, with the characters `/ \ < > : ( )` replaced by `_`, for example `com.example.MySpec_my test`. Whenever a
property test runs, this seed is detected if the file exists, and used as the test's global seed in place of a generated one, so the test repeats the values it failed with. Next time
the test is successful, the seed file will be removed. If the failed test's seed was set in `PropTestConfig`, nothing is
written: that seed is already in the test, and a saved seed is always read back as a global seed.

:::tip
This feature can be disabled by setting `PropertyTesting.writeFailedSeed = false`, or the `kotest.proptest.seed.write-failed`
system property to `false`.
:::

### Precedence

The seed of a property test is chosen in this order:

1. a seed set in `PropTestConfig(seed = …)`, used as it is;
2. otherwise, a seed derived from the global seed, which is, in order:
   1. the supplied global seed, `PropertyTesting.defaultSeed` or the `kotest.proptest.default.seed` system property;
   2. the global seed saved when this test last failed;
   3. the global seed generated for this run.

### Failing when seeds set

Some users prefer to avoid manually specifying seeds. They want to use them locally only, when developing, but to avoid
checking them in. If this is your style, then set `PropertyTesting.failOnSeed = true` or the system property
`kotest.proptest.seed.fail-if-set` to `true` on your server.

Then if a seed is set in `PropTestConfig`, the test suite will fail. Since 6.3, supplying the global seed does not count,
so a failed run can still be repeated with `kotest.proptest.default.seed`.
