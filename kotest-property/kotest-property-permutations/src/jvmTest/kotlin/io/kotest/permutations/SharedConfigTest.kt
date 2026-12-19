@file:Suppress("RETURN_VALUE_NOT_USED_COERCION")

package io.kotest.permutations

import io.kotest.common.ExperimentalKotest
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

@OptIn(ExperimentalKotest::class)
@EnabledIf(LinuxOnlyGithubCondition::class)
class SharedConfigTest : FunSpec() {
   init {
      test("shared config should be used when passed to the permutation function") {

         // create a shared configuration
         val context = permconfig {
            iterations = 42 // run this property test 42 times
         }

         permutations(context) {
            check { }
         }.attempts shouldBe 42

         permutations(context) {
            check { }
         }.attempts shouldBe 42
      }

      test("coverage from the shared config should be checked") {
         val shared = permconfig {
            coverage {
               count("parity", "even", 10)
            }
         }

         val message = shouldThrowAny {
            permutations(shared) {
               iterations = 10
               check {
                  classify("parity", "odd")
               }
            }
         }.message

         message shouldContain "Required coverage count for [even] under label [parity] was 10 but actual was 0"
      }

      test("coverage in the permutation block should override the shared coverage") {
         val shared = permconfig {
            coverage {
               count("parity", "even", 10)
            }
         }

         permutations(shared) {
            iterations = 10
            check {
               classify("parity", "odd")
            }
            coverage {
               count("parity", "odd", 10)
            }
         }.attempts shouldBe 10
      }

      test("before and after from the shared config should be invoked for each permutation") {
         var befores = 0
         var afters = 0
         val shared = permconfig {
            before {
               befores++
            }
            after {
               afters++
            }
         }

         permutations(shared) {
            iterations = 10
            check {

            }
         }

         befores shouldBe 10
         afters shouldBe 10
      }

      test("before and after in the permutation block should override the shared callbacks") {
         var sharedBefores = 0
         var sharedAfters = 0
         var befores = 0
         var afters = 0
         val shared = permconfig {
            before {
               sharedBefores++
            }
            after {
               sharedAfters++
            }
         }

         permutations(shared) {
            iterations = 3
            before {
               befores++
            }
            after {
               afters++
            }
            check {

            }
         }

         befores shouldBe 3
         afters shouldBe 3
         sharedBefores shouldBe 0
         sharedAfters shouldBe 0
      }
   }
}
