package com.sksamuel.kotest.engine.tags

import io.kotest.core.NamedTag
import io.kotest.core.annotation.EnabledIf
import io.kotest.core.annotation.LinuxOnlyGithubCondition
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.tags.Expression
import io.kotest.engine.tags.Parser
import io.kotest.engine.tags.expression
import io.kotest.engine.tags.isActive
import io.kotest.inspectors.forAll
import io.kotest.matchers.shouldBe

@EnabledIf(LinuxOnlyGithubCondition::class)
class TagParserTest : FunSpec() {
   init {

      test("ident") {
         Parser.from("mytag").expression() shouldBe Expression.Identifier("mytag")
      }

      test("or") {
         Parser.from("mytag | othertag").expression() shouldBe Expression.Or(
            Expression.Identifier("mytag"),
            Expression.Identifier("othertag")
         )
      }

      test("and") {
         Parser.from("mytag & othertag").expression() shouldBe Expression.And(
            Expression.Identifier("mytag"),
            Expression.Identifier("othertag")
         )
      }

      test("not") {
         Parser.from("!mytag").expression() shouldBe Expression.Not(Expression.Identifier("mytag"))
      }

      // & binds tighter than |, so `a & b | c` parses as Or(And(a, b), c)
      test("and binds tighter than or") {
         Parser.from("a & b | c").expression() shouldBe Expression.Or(
            Expression.And(
               Expression.Identifier("a"),
               Expression.Identifier("b")
            ),
            Expression.Identifier("c")
         )
      }

      test("advanced") {
         Parser.from("(mytag & !othertag | thistag) & thattag").expression() shouldBe Expression.And(
            Expression.Or(
               Expression.And(
                  Expression.Identifier("mytag"),
                  Expression.Not(Expression.Identifier("othertag"))
               ),
               Expression.Identifier("thistag")
            ),
            Expression.Identifier("thattag")
         )
      }

      // `&` and `|` cannot be part of a tag name, so spaces around them are optional
      test("operators without surrounding spaces") {
         listOf("a&b", "a& b", "a &b").forAll {
            Parser.from(it).expression() shouldBe Parser.from("a & b").expression()
         }
         listOf("a|b", "a| b", "a |b").forAll {
            Parser.from(it).expression() shouldBe Parser.from("a | b").expression()
         }
         Parser.from("!a&!b").expression() shouldBe Parser.from("!a & !b").expression()
         Parser.from("(a|b)&!c|d").expression() shouldBe Parser.from("(a | b) & !c | d").expression()
         Parser.from("a&(b|c)").expression() shouldBe Parser.from("a & (b | c)").expression()
      }

      // the IntelliJ plugin generates tags like these for data tests
      test("operators without surrounding spaces next to tags with dots") {
         Parser.from("kotest.data.10&!kotest.data.15").expression() shouldBe Expression.And(
            Expression.Identifier("kotest.data.10"),
            Expression.Not(Expression.Identifier("kotest.data.15"))
         )
      }

      test("exclusions without surrounding spaces should exclude each tag") {
         val expr = Parser.from("!slow&!flaky").expression()
         expr.isActive(NamedTag("slow")) shouldBe false
         expr.isActive(NamedTag("flaky")) shouldBe false
         expr.isActive(NamedTag("fast")) shouldBe true
      }

      test("odd characters") {
         Parser.from("(my#%#e123!#!@TAG & !____9123231.... | '''',.''/'l/'l/''/'''') & thattag")
            .expression() shouldBe Expression.And(
            Expression.Or(
               Expression.And(
                  Expression.Identifier("my#%#e123!#!@TAG"),
                  Expression.Not(Expression.Identifier("____9123231...."))
               ),
               Expression.Identifier("'''',.''/'l/'l/''/''''")
            ),
            Expression.Identifier("thattag")
         )
      }
   }
}
