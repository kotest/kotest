package com.sksamuel.donotdiscover

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

var tests = 0

// selected explicitly by the Gradle filter, so it should run despite @DoNotDiscover
@DoNotDiscover
class HeavySpec : FunSpec() {
   init {
      afterProject {
         tests shouldBe 2
      }
      test("root") { tests++ }
      context("context") {
         test("nested") { tests++ }
      }
   }
}

// not matched by the Gradle filter
class OtherSpec : FunSpec() {
   init {
      test("splat!") { error("splat!") }
   }
}
