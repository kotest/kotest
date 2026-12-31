package com.sksamuel.kotest.framework.symbol.processor

import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import io.kotest.core.spec.style.FunSpec
import io.kotest.framework.symbol.processor.KotestSymbolProcessor
import io.kotest.matchers.collections.shouldContainExactly

class KotestSymbolProcessorTest : FunSpec({

   // see https://github.com/kotest/kotest/issues/6447
   test("should declare the project config file as a dependency of the generated file") {
      val codeGenerator = SimpleCodeGenerator()
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = codeGenerator,
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      val specFile = SimpleKSFile("MySpec.kt")
      val configFile = SimpleKSFile("MyConfig.kt")

      val processor = KotestSymbolProcessor(env)
      processor.visitor.specs.add(SimpleKSClassDeclaration("com.sksamuel.MySpec", containingFile = specFile))
      processor.visitor.configs.add(SimpleKSClassDeclaration("com.sksamuel.MyConfig", containingFile = configFile))
      processor.finish()

      codeGenerator.dependencies.single().originatingFiles.shouldContainExactly(specFile, configFile)
   }
})
