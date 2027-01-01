# Kotest Framework Reference (6.2)

Configuration, data-driven testing, coroutines, filtering, and extensions. Every snippet uses
Kotest 6.x APIs. Many 5.x names were renamed or removed; see [KNOWN-ISSUES.md](KNOWN-ISSUES.md).

## Configuration Resolution Order

Most specific wins:

1. Test `.config(...)`
2. Spec properties (`timeout = ...`, `isolationMode = ...` inside the spec `init`)
3. Spec `defaultTestConfig`
4. `PackageConfig` (nearest package first, then parent packages) — JVM only
5. `ProjectConfig`
6. System properties / environment variables

## Test Config

```kotlin
test("name").config(
   enabled = true,
   enabledIf = { System.getenv("CI") != null },   // (TestCase) -> Boolean
   enabledOrReasonIf = { Enabled.disabled("not on CI") },
   timeout = 5.seconds,               // whole test, including all invocations
   invocationTimeout = 1.seconds,     // per invocation
   invocations = 3,
   retries = 2, retryDelay = 100.milliseconds,
   tags = setOf(Slow),
   severity = TestCaseSeverityLevel.CRITICAL,
   blockingTest = true,               // JVM: run on a dedicated thread so timeouts can interrupt blocking code
   coroutineTestScope = true,         // run inside kotlinx-coroutines-test with virtual time
   coroutineDebugProbes = true,       // JVM: dump coroutines on failure
   extensions = listOf(MyTestCaseExtension()),
) { /* ... */ }
```

Containers (`context`, `describe`, `given`, …) take a smaller set, including `failfast = true`.

### Spec-level defaults

```kotlin
class MySpec : FunSpec() {
   init {
      isolationMode = IsolationMode.InstancePerRoot
      failfast = true
      coroutineTestScope = true
      defaultTestConfig = DefaultTestConfig(timeout = 2.seconds, retries = 3)  // io.kotest.core.test.config
      test("a") { }
   }
}
```

`DefaultTestConfig` accepts most `.config` parameters (timeout, invocationTimeout, invocations, assertSoftly,
tags, severity, enabledIf, assertionMode, blockingTest, coroutineTestScope, failfast, retries, retryDelay).

## Project Config

```kotlin
package io.kotest.provided

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.core.spec.IsolationMode
import io.kotest.core.test.AssertionMode
import io.kotest.engine.concurrency.SpecExecutionMode
import io.kotest.engine.concurrency.TestExecutionMode
import kotlin.time.Duration.Companion.seconds

class ProjectConfig : AbstractProjectConfig() {
   override val timeout = 10.seconds
   override val isolationMode = IsolationMode.InstancePerRoot
   override val assertionMode = AssertionMode.Error       // fail tests with no assertions
   override val globalAssertSoftly = true
   override val specExecutionMode = SpecExecutionMode.LimitedConcurrency(4)  // Sequential | Concurrent | LimitedConcurrency(n)
   override val testExecutionMode = TestExecutionMode.Sequential
   override val coroutineTestScope = true
   override val failfast = true                // per spec
   override val projectWideFailFast = true     // stop the whole run on first failure
   override val retries = 1
   override val extensions = listOf(MyProjectExtension())

   override suspend fun beforeProject() { }
   override suspend fun afterProject() { }
}
```

Discovery:

- **JVM** — `io.kotest.provided.ProjectConfig`, or a class named `ProjectConfig` in the common package of all
  specs (6.2), or the FQN in the `kotest.framework.config.fqn` system property **set on the test task**:
  `tasks.withType<Test>().configureEach { systemProperty("kotest.framework.config.fqn", "com.x.MyConfig") }`.
- **JS / Wasm / Native** — KSP finds any `AbstractProjectConfig` subclass anywhere; only one is allowed.
- Prefer `class` over `object`: Native requires a class.
- `specExecutionMode` concurrency is JVM only; other platforms always run specs sequentially.
  `testExecutionMode` works on every platform: on JVM (and Native, 6.3+) tests run on real threads; on JS/Wasm,
  and on Native ≤ 6.2, they interleave on a single thread at suspension points.
- Concurrent specs/tests are launched on a dispatcher Kotest picks. To pick the dispatcher yourself,
  set `override val coroutineDispatcherFactory = FixedCoroutineDispatcherFactory(myDispatcher)`
  (`io.kotest.engine.coroutines`, 6.3+); a configured factory's dispatcher always wins over Kotest's.

### Output capture (6.3+, JVM)

Quiet console, but a failing test's output is still shown, including under concurrent specs:

```kotlin
import io.kotest.core.config.OutputCapture

class ProjectConfig : AbstractProjectConfig() {
   override val outputCapture = OutputCapture.OnFailure   // Never (default) | OnFailure | Always
   override val outputCaptureMaxBytes = 1024 * 1024        // per test; oldest output dropped beyond this
}
```

- Captures `System.out`/`System.err`, so it works for `println` and any console logger. No logging dependency or
  logback/log4j config changes needed.
- Writes are attributed by the test's coroutine (across `withContext`, child coroutines, dispatcher switches), not
  by thread, so neighbouring concurrent tests never leak into each other's output.
- Reported as JUnit Platform `stdout`/`stderr` report entries plus console output just before the test finishes, so
  Gradle attaches it to the right test.
- Threads the test doesn't run on (app thread pools) aren't attributed and pass straight through. Carry the test
  with `CurrentTestCase.wrap(runnable)` / `CurrentTestCase.asContextElement()` (`io.kotest.engine.test`,
  `@ExperimentalKotest`).
- Also settable per spec (`outputCapture = OutputCapture.OnFailure` in the spec), per package, or per test
  (`test("x").config(outputCapture = OutputCapture.Always) { }`).
- `override val outputCaptureSpecThreads = true` also attributes threads created while a spec runs (e.g. its
  server's worker pool) to the spec's running test, while the spec runs one test at a time. Opt-in: a pool
  shared across specs hands its new threads to whichever spec submitted work. For such pools pass
  `CurrentTestCase.unownedThreadFactory()` as the `ThreadFactory` (e.g.
  `Executors.newCachedThreadPool(CurrentTestCase.unownedThreadFactory())`, or any library option taking a
  `ThreadFactory`); its threads never belong to a spec.
- The Spring extension loads application contexts on threads that belong to no spec, since Spring shares cached
  contexts across specs, and adds a `TaskDecorator` so `@Async` tasks run as the test that submitted them (on Spring
  Boot before 4, only when the application defines no `TaskDecorator` of its own; otherwise wrap tasks in
  `CurrentTestCase.wrap` in that decorator). The Testcontainers project-scoped extensions keep their shared
  HikariCP pool threads and container log threads unowned too.
- System property / env var: `kotest.framework.output.capture` / `KOTEST_FRAMEWORK_OUTPUT_CAPTURE`.

### Package Config (JVM)

```kotlin
package com.example.payments

class PackageConfig : AbstractPackageConfig() {   // name must be exactly PackageConfig
   override val timeout = 5.seconds
   override val failfast = true
}
```

Applies to specs in that package and in sub-packages.

## Isolation Modes

| Mode                       | Behaviour                                                       |
|----------------------------|-----------------------------------------------------------------|
| `SingleInstance` (default) | One spec instance; all tests share fields                       |
| `InstancePerRoot`          | Fresh instance per root test (recommended when state leaks)     |
| `InstancePerTest`          | Deprecated in docs; prefer `InstancePerRoot`                    |
| `InstancePerLeaf`          | Deprecated in docs; prefer `InstancePerRoot`                    |

## Data-Driven Testing

These functions are built into `kotest-framework-engine` (import `io.kotest.datatest.*`). The 5.x
`kotest-framework-datatest` artifact no longer exists.

Each style has **leaf** variants (rows become tests) and **container** variants (rows become groups you nest
tests inside):

| Style        | Leaf                    | Container                                     |
|--------------|-------------------------|-----------------------------------------------|
| FunSpec      | `withTests`             | `withContexts`                                |
| FreeSpec     | `withTests`             | `withContexts`                                |
| DescribeSpec | `withIts`               | `withDescribes`, `withContexts`               |
| ShouldSpec   | `withShoulds`           | `withContexts`                                |
| ExpectSpec   | `withExpects`           | `withContexts`                                |
| FeatureSpec  | `withScenarios`         | `withFeatures`                                |
| BehaviorSpec | `withThens`             | `withGivens`, `withWhens`, `withAnds`, `withContexts` |
| WordSpec     | —                       | `withWhens`, `withShoulds`                    |
| StringSpec   | `withData` (leaf)       | —                                             |

`withData` still works everywhere. It maps to the container variant (except in StringSpec).

```kotlin
import io.kotest.datatest.withTests
import io.kotest.datatest.withContexts

data class Triple(val a: Int, val b: Int, val c: Int)

class PythagTest : FunSpec({
   withTests(Triple(3, 4, 5), Triple(5, 12, 13)) { (a, b, c) ->
      a * a + b * b shouldBe c * c
   }

   // custom names
   withTests(nameFn = { "${it.a}² + ${it.b}²" }, Triple(3, 4, 5), Triple(6, 8, 10)) { (a, b, c) ->
      a * a + b * b shouldBe c * c
   }

   // map keys become test names
   withTests(mapOf("zero" to 0, "one" to 1)) { n -> (n >= 0) shouldBe true }

   // nesting: containers outside, leaf innermost
   withContexts("dev", "prod") { env ->
      withTests(1, 2) { n -> check(env, n) }
   }
})
```

Rules:

- The vararg form needs at least 2 rows. For a single row, pass a `List`.
- Default names come from `toString()` of "stable" types (data classes, primitives, enums). Otherwise implement
  `WithDataTestName`, annotate with `@IsStableType`, or pass `nameFn`.
- **JS / Native**: the innermost data scope must be a leaf (`withTests`/`withIts`/…), not a container.
- Run only data tests with `KOTEST_TAGS=kotest.data`.

## Coroutines

Every test body is a `suspend` function. You never need `runBlocking`.

### Virtual time

```kotlin
import io.kotest.core.test.testCoroutineScheduler
import kotlin.time.Duration.Companion.days

test("long delay without waiting").config(coroutineTestScope = true) {
   val job = launch { delay(1.days) }
   testCoroutineScheduler.advanceTimeBy(1.days)
   testCoroutineScheduler.runCurrent()
   job.isCompleted shouldBe true
}
```

- Kotest ≤ 6.2.6 does not expose `kotlinx-coroutines-test` transitively; there, calling scheduler methods
  (`advanceTimeBy`, `runCurrent`, …) requires `testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:<version>")`.
- Inside `coroutineTestScope = true` the test body runs under `runTest`, so the receiver is a `TestScope`.
  Since 6.2.6 the ambient coroutine context (for example Spring's) is propagated into it.
- `eventually`/`continually`/`until` always use **wall-clock** time, even with `coroutineTestScope`.
- Use `blockingTest = true` when the code blocks a thread (`Thread.sleep`, JDBC) and you need `timeout` to fire.

### Dispatchers.Main (Android ViewModels)

`beforeSpec`, `beforeTest` and `afterTest` run **outside** `runTest`. For a root test their `coroutineContext` holds
Kotest's event loop, not a `TestDispatcher`, so `Dispatchers.setMain(coroutineContext[CoroutineDispatcher]!!)` there
installs the wrong dispatcher and `advanceUntilIdle()` never runs the `Main` coroutines. `beforeInvocation` and
`afterInvocation` run **inside** `runTest`, so use them for a fresh scheduler per root test:

```kotlin
import io.kotest.core.test.testCoroutineScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

class ViewModelTest : FunSpec({
   coroutineTestScope = true

   beforeInvocation { testCase, _ ->
      if (testCase.parent == null) {
         Dispatchers.setMain(StandardTestDispatcher(currentCoroutineContext().testCoroutineScheduler))
      }
   }
   afterInvocation { testCase, _ ->
      if (testCase.parent == null) Dispatchers.resetMain()
   }

   test("loads") {
      val viewModel = MyViewModel()   // create it after setMain, so it binds to the test scheduler
      viewModel.load()
      testCoroutineScheduler.advanceUntilIdle()
      viewModel.state.value shouldBe Loaded
   }
})
```

- Guard on `testCase.parent == null`: nested tests run inside their root test's `runTest` and share its scheduler
  (6.1.3+), and resetting `Main` after a nested test leaves the rest of its container without `Main`. Does not work
  with `IsolationMode.InstancePerTest`.
- To share one scheduler across the spec (for example a view model created in `beforeSpec`), call
  `Dispatchers.setMain(StandardTestDispatcher())` in `beforeSpec` and `Dispatchers.resetMain()` in `afterSpec`:
  `runTest` reuses a `TestDispatcher` it finds on `Main`.
- `Dispatchers.Main` is global: don't run specs that replace it concurrently with other specs that use it.

## Fail Fast

```kotlin
context("checkout flow").config(failfast = true) {
   test("add to cart") { }
   test("pay") { }       // skipped if "add to cart" fails
}
```

You can also set `failfast = true` at spec level, `override val failfast = true` in ProjectConfig, or
`projectWideFailFast = true` to abort the whole run.

## Tags and Filtering

```kotlin
object Slow : Tag()
object Database : Tag()

test("big import").config(tags = setOf(Slow, Database)) { }

@Tags("Integration")              // spec-level tag
class RepoTest : FunSpec({ })
```

Run with:

```bash
KOTEST_TAGS="Database & !Slow" ./gradlew test              # env var, every platform (6.1+)
KOTEST_INCLUDE_PATTERN='com.example.*' ./gradlew test        # filter specs/tests by pattern; ';' separates patterns
./gradlew test --tests "com.example.RepoTest"                # Gradle filter (JVM and KMP)
./gradlew test --tests "com.example.RepoTest.context -- leaf name"   # nested test
```

`./gradlew test -Dkotest.tags=...` does **not** reach the test JVM, because Gradle doesn't forward `-D` to
test workers. Either use the env var or set the system property on the task:

```kotlin
tasks.withType<Test>().configureEach {
   systemProperty("kotest.tags", System.getProperty("kotest.tags") ?: "")
}
```

Focus and disable while iterating: prefix a test with `f:` (`test("f:only this")`) to run only that root test,
or with `x` (`xtest`, `xdescribe`, `xcontext`) to disable it. `KOTEST_TEST_ENABLED_OVERRIDE=true` forces
disabled tests to run.

Opt-in specs (6.3+, all platforms): annotate a spec with `@DoNotDiscover` (`io.kotest.core.annotation.DoNotDiscover`)
to skip it in normal runs. It runs only when selected by its fully qualified name, eg
`./gradlew test --tests "com.example.HeavyIntegrationSpec"` (a test path after the name also counts), a
`KOTEST_INCLUDE_PATTERN` naming it, running that spec or a test in it from IntelliJ, or re-running its failed tests.
Package and wildcard patterns (`--tests "com.example.*"`), simple names (`--tests HeavyIntegrationSpec`) and
Maven `-Dtest=` do not select it; `KOTEST_TEST_ENABLED_OVERRIDE=true` forces it to run.

## Lifecycle Hooks

```kotlin
class DbTest : FunSpec({
   beforeSpec { }          // once, before the first test (only if a test runs)
   afterSpec { }
   beforeEach { }          // before each leaf test
   afterEach { (testCase, result) -> }
   beforeContainer { }     // before each container
   beforeTest { }          // before every test, leaf or container
   beforeInvocation { _, i -> }
   finalizeSpec { kclass, results -> }   // after all instances of the spec finish

   val conn = autoClose(Database.connect())     // closed after the spec
   val dir = tempdir()                          // JVM; deleted after the spec (keepOnFailure = true to keep)
   val file = tempfile(suffix = ".json")        // JVM
})
```

## Extensions

Listeners observe lifecycle events; extensions can change execution. Both live in
`io.kotest.core.listeners` / `io.kotest.core.extensions`.

```kotlin
class DbListener : BeforeSpecListener, AfterSpecListener {
   override suspend fun beforeSpec(spec: Spec) = Db.start()
   override suspend fun afterSpec(spec: Spec) = Db.stop()
}

class TimingExtension : TestCaseExtension {
   override suspend fun intercept(testCase: TestCase, execute: suspend (TestCase) -> TestResult): TestResult {
      val start = TimeSource.Monotonic.markNow()
      return execute(testCase).also { println("${testCase.name.name}: ${start.elapsedNow()}") }
   }
}

class MySpec : FunSpec({
   extension(DbListener())          // per spec; returns the extension
   extension(TimingExtension())
})
// or globally: ProjectConfig.extensions = listOf(...)
```

Other interfaces: `BeforeTestListener`, `AfterTestListener`, `BeforeProjectListener`, `AfterProjectListener`,
`SpecExtension`, `ProjectExtension`, `TagExtension`, `EnabledExtension`, and `MountableExtension` (used with `install`).
`@AutoScan` was removed in 6.0, so register every extension explicitly.
An `AfterProjectListener` registered on a spec (`extension(...)`, `install(...)`, `override val extensions` or
`@ApplyExtension`) runs once after the project, even when many specs register the same instance, and after every
spec's `afterProject { }` block, so those blocks can still use the resources (eg a container) that it owns.
`@ApplyExtension` creates a new instance of a class for each spec, and each instance runs; use an `object` to share
one. In 6.3.0 and earlier it never ran (#6387, #6406): there, register it in project config or use the
`afterProject { }` DSL. A `BeforeProjectListener` registered on a spec never runs, since the project has already
started by the time a spec is created.

### Testcontainers (`io.kotest.extensions:kotest-extensions-testcontainers`, JVM)

```kotlin
val redis = install(TestContainerSpecExtension(GenericContainer("redis:7-alpine"))) {
   withExposedPorts(6379)
}
val ds: DataSource = install(JdbcDatabaseContainerSpecExtension(PostgreSQLContainer("postgres:16"))) {
   maximumPoolSize = 4
}
val compose = install(ComposeContainerSpecExtension.fromResource("docker-compose.yml"))
```

- Use the `*ProjectExtension` variants (`TestContainerProjectExtension`, `JdbcDatabaseContainerProjectExtension`,
  `ComposeContainerProjectExtension`) to share one container across specs.
- `TestContainerExtension`, `ContainerExtension`, `JdbcTestContainerExtension`, `SharedTestContainerExtension`, and
  `DockerComposeContainersExtension` are deprecated and will be removed in 6.3.

### Kubernetes (`kotest-extensions-kubernetes`, package `io.kotest.extensions.kubernetes`, JVM)

Matchers over fabric8 `kubernetes-client-api` resource types (bring your own `KubernetesClient`):

```kotlin
configMap.metadata should haveName("app")
configMap.metadata should haveOwnerReferences(ownerRef)
configMap should haveMetadata(haveName("app"))
pod should haveSpec(matcher)      // spec/status read via the resource's JavaBean accessor
client.resource(configMap).shouldEventually(haveNoDiffTo(expected, ignoreGeneratedFields()))
```

- `shouldEventually` / `shouldEventuallyNot` poll the live `Resource<T>` until the matcher passes / stops passing.
- `awaitWatchEvent(Watcher.Action.MODIFIED, timeout) { it -> resource.watch(it) }` waits for a watch event.
- `isolatedNamespace(client)` gives a spec its own generated namespace; register with `extension(...)` and use
  the returned `name`.

### Koin (`kotest-extensions-koin`, package `io.kotest.koin`)

```kotlin
class ServiceTest : FunSpec(), KoinTest {
   init {
      extension(KoinExtension { listOf(appModule()) })   // module factory: fresh modules per test (6.2.4)
      // KoinExtension(module = appModule, mode = KoinLifecycleMode.Root) to share across a root's leaves
      test("x") { get<Service>().ping() shouldBe "pong" }
   }
}
```

### Spring (`kotest-extensions-spring`)

```kotlin
@SpringBootTest
@ApplyExtension(SpringExtension::class)   // required for constructor injection; extension() in init is too late
class ControllerTest(private val service: MyService) : FunSpec({
   test("wired") { service.shouldNotBeNull() }
})
```

### System, clock, and locale (`io.kotest:kotest-extensions`, JVM)

```kotlin
withEnvironment("API_URL", "http://localhost") { }    // io.kotest.extensions.system
withSystemProperty("feature.x", "on") { }
withDefaultLocale(Locale.FRANCE) { }                    // io.kotest.extensions.locale
val clock = TestClock(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)   // io.kotest.extensions.clock
clock.plus(5.minutes)
```

`withEnvironment` mutates the process environment and is not safe with concurrent tests.

## Gradle Plugin (`id("io.kotest")`)

Required for JS, Wasm, and Native (together with KSP). Optional on the JVM, where it adds IntelliJ jump-to-source and
rerun-from-tree support.

```kotlin
kotest {
   kotestVersion          // read-only (6.2.6): the plugin's Kotest version, to keep artifacts aligned
   customGradleTask = false       // true = run JVM tests via `jvmKotest`/`kotest` task instead of Test task
   alwaysRerunTests = true        // @ExperimentalKotest: disable Gradle up-to-date caching for tests
   enablePowerAssert = true       // @ExperimentalKotest (6.2): wire Power Assert for shouldBe (6.3+: also shouldNotBe, shouldBeTrue, shouldBeFalse)
   truncateTestNamesInGradle = true  // Gradle 9.3+ long test path fix
   showIgnoreReasons = true
}

dependencies {
   testImplementation("io.kotest:kotest-assertions-json:${kotest.kotestVersion.get()}")
}
```

## Custom Spec Styles (6.2)

To build your own DSL, extend `io.kotest.core.spec.AbstractSpec`, annotate the DSL functions with
`@TestRunnable`, and register tests with
`add(TestDefinitionBuilder.builder(TestNameBuilder.builder(name).build(), TestType.Test).build(body))`.
Nested scopes extend `AbstractTestScope`. The IntelliJ plugin picks up custom styles automatically. For the full
walkthrough, see https://kotest.io/docs/framework/custom-styles.html.

## Test Factories

Reusable test suites are built with style-matched factory functions (`funSpec { ... }`, `describeSpec { ... }`, etc.)
and included at the root of a spec with `include(factory)` or `include("prefix", factory)`.

From 6.3+, factories can also be included inside any container scope (`context`, `describe`, `given`, etc.):

```kotlin
class MySpec : FunSpec({
   context("with shared suite") {
      include(myFactory())
      include("prefixed", myFactory())
   }
})
```

Container-level `include` runs after the spec has started, so factories that register `beforeSpec` or a `SpecExtension`
throw `InvalidDslException` (include them at spec root or register those hooks on the spec instead). `afterSpec`
callbacks from container-included factories still run when the spec finishes.
