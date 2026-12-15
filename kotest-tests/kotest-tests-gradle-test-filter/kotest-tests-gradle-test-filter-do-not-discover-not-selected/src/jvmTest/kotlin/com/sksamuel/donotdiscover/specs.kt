package com.sksamuel.donotdiscover

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

var tests = 0

// without a filter naming it explicitly, a @DoNotDiscover spec should not even be instantiated
@DoNotDiscover
class HeavySpec : FunSpec() {
   init {
      error("@DoNotDiscover spec should not be instantiated")
   }
}

class PlainSpec : FunSpec() {
   init {
      afterProject {
         tests shouldBe 1
      }
      test("root") { tests++ }
   }
}

// object specs are created when their class is initialized, so discovery must not initialize the class
@DoNotDiscover
object HeavyObjectSpec : FunSpec() {
   init {
      error("@DoNotDiscover object spec should not be initialized")
   }
}
