package io.kotest.engine.launcher

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.Ignored
import io.kotest.core.annotation.Isolate
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.SpecRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.TestEngineLauncher
import io.kotest.engine.listener.CollectingTestEngineListener
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldBeEmpty

// object specs whose initializer throws: the launcher must skip them without initializing the class

@DoNotDiscover
object ThrowingInitDoNotDiscoverSpec : FunSpec({
   error("ThrowingInitDoNotDiscoverSpec was initialized")
})

@Ignored
object ThrowingInitIgnoredSpec : FunSpec({
   error("ThrowingInitIgnoredSpec was initialized")
})

@EnabledIf(LinuxOnlyGithubCondition::class)
@Isolate
class LauncherSpecClassesTest : FunSpec({

   test("--specs loads the named classes without initializing them") {
      val classes = specClasses(
         "${ThrowingInitDoNotDiscoverSpec::class.java.name};${ThrowingInitIgnoredSpec::class.java.name}"
      )
      classes.shouldContainExactly(ThrowingInitDoNotDiscoverSpec::class, ThrowingInitIgnoredSpec::class)
   }

   test("--specs scan loads the found classes without initializing them") {
      specClasses("scan").shouldContainAll(ThrowingInitDoNotDiscoverSpec::class, ThrowingInitIgnoredSpec::class)
   }

   test("the engine skips the loaded specs without instantiating them") {
      val classes = specClasses(
         "${ThrowingInitDoNotDiscoverSpec::class.java.name};${ThrowingInitIgnoredSpec::class.java.name}"
      )
      val collector = CollectingTestEngineListener()
      val result = TestEngineLauncher()
         .withListener(collector)
         .withoutEnvFilters()
         .withSpecRefs(classes.map { SpecRef.Reference(it, it.java.name) })
         .execute()
      result.errors.shouldBeEmpty()
      collector.specs[ThrowingInitDoNotDiscoverSpec::class]!!.isIgnored.shouldBeTrue()
      collector.specs[ThrowingInitIgnoredSpec::class]!!.isIgnored.shouldBeTrue()
   }
})
