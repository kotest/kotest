package com.sksamuel.kotest.framework.symbol.processor

import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.Modifier
import io.kotest.core.spec.style.FunSpec
import io.kotest.framework.symbol.processor.TestEngineGenerator
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.lang.reflect.Proxy

class TestEngineGeneratorTest : FunSpec({

   // see https://github.com/kotest/kotest/issues/5168
   test("handle test classes having the same name in different packages") {
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = SimpleCodeGenerator(),
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      val file = TestEngineGenerator(env).createFileSpec(
         specs = listOf(
            SimpleKSClassDeclaration("com.sksamuel.a.MyTestSpec",),
            SimpleKSClassDeclaration("com.sksamuel.b.MyTestSpec",),
            SimpleKSClassDeclaration("com.sksamuel.c.OtherTestSpec",),
         ),
         configs = listOf(SimpleKSClassDeclaration("com.sksamuel.MyConfig",)),
      ).toString()

      file shouldContain """import com.sksamuel.a.MyTestSpec as MyTestSpec_0"""
      file shouldContain """import com.sksamuel.b.MyTestSpec as MyTestSpec_1"""
      file shouldContain """import com.sksamuel.c.OtherTestSpec as OtherTestSpec_2"""

      file shouldContain """SpecRef.Function ({ `MyTestSpec_0`() }, `MyTestSpec_0`::class, "com.sksamuel.a.MyTestSpec")"""
      file shouldContain """SpecRef.Function ({ `MyTestSpec_1`() }, `MyTestSpec_1`::class, "com.sksamuel.b.MyTestSpec")"""
      file shouldContain """SpecRef.Function ({ `OtherTestSpec_2`() }, `OtherTestSpec_2`::class, "com.sksamuel.c.OtherTestSpec")"""
   }

   test("should specify config when present") {
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = SimpleCodeGenerator(),
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      val file = TestEngineGenerator(env).createFileSpec(
         specs = listOf(
            SimpleKSClassDeclaration("com.sksamuel.a.MyTestSpec",),
         ),
         configs = listOf(SimpleKSClassDeclaration("com.sksamuel.MyConfig",)),
      ).toString()

      file.shouldContain("val config = com.sksamuel.MyConfig()")
   }

   // see https://github.com/kotest/kotest/issues/5621
   // Without an underscore separator, "Spec1" at index 0 produces alias "Spec10",
   // which clashes with "Spec" at index 10 also producing "Spec10".
   test("import alias underscore separator prevents clash between spec name digits and index digits") {
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = SimpleCodeGenerator(),
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      // Build a list where Spec1 lands at index 0 and Spec lands at index 10.
      // Without underscore: both would produce the alias "Spec10".
      val specs = mutableListOf(SimpleKSClassDeclaration("com.example.Spec1"))
      repeat(9) { i -> specs.add(SimpleKSClassDeclaration("com.example.Filler$i")) }
      specs.add(SimpleKSClassDeclaration("com.example.Spec"))

      val file = TestEngineGenerator(env).createFileSpec(specs, emptyList()).toString()

      file shouldContain """import com.example.Spec1 as Spec1_0"""
      file shouldContain """import com.example.Spec as Spec_10"""
   }

   test("handle empty configs") {
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = SimpleCodeGenerator(),
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      val file = TestEngineGenerator(env).createFileSpec(
         specs = listOf(
            SimpleKSClassDeclaration("com.sksamuel.a.MyTestSpec",),
         ),
         configs = emptyList(),
      ).toString()

      file shouldContain """val config = null"""
   }


   test("passes @DoNotDiscover to the spec ref so non-JVM platforms can see it") {
      val env = SymbolProcessorEnvironment(
         options = emptyMap(),
         kotlinVersion = KotlinVersion.CURRENT,
         apiVersion = KotlinVersion.CURRENT,
         compilerVersion = KotlinVersion.CURRENT,
         codeGenerator = SimpleCodeGenerator(),
         logger = NoOpKSPLogger,
         platforms = listOf(DefaultJsPlatformInfo),
      )
      val file = TestEngineGenerator(env).createFileSpec(
         specs = listOf(
            SimpleKSClassDeclaration(
               "com.sksamuel.a.HeavySpec",
               annotationNames = listOf("io.kotest.core.annotation.DoNotDiscover"),
            ),
            SimpleKSClassDeclaration(
               "com.sksamuel.a.OtherAnnotationSpec",
               annotationNames = listOf("com.sksamuel.a.Unrelated"),
            ),
            SimpleKSClassDeclaration("com.sksamuel.a.PlainSpec"),
         ),
         configs = emptyList(),
      ).toString()

      file shouldContain """SpecRef.Function ({ `HeavySpec_0`() }, `HeavySpec_0`::class, "com.sksamuel.a.HeavySpec", listOf(io.kotest.core.annotation.DoNotDiscover()))"""
      file shouldContain """SpecRef.Function ({ `OtherAnnotationSpec_1`() }, `OtherAnnotationSpec_1`::class, "com.sksamuel.a.OtherAnnotationSpec"),"""
      file shouldContain """SpecRef.Function ({ `PlainSpec_2`() }, `PlainSpec_2`::class, "com.sksamuel.a.PlainSpec"),"""
      file shouldNotContain "Unrelated"
   }

   test("renders the arguments of captured annotations") {
      val platform = SimpleKSClassDeclaration("io.kotest.common.Platform", classKind = ClassKind.ENUM_CLASS)
      val jvm = SimpleKSClassDeclaration(
         "io.kotest.common.Platform.JVM",
         classKind = ClassKind.ENUM_ENTRY,
         parentDeclaration = platform,
      )
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.AnnotatedSpec",
         annotations = listOf(
            SimpleKSAnnotation("io.kotest.core.annotation.Ignored", mapOf("reason" to "100% \$broken \"q\"")),
            SimpleKSAnnotation("io.kotest.core.annotation.Tags", mapOf("values" to listOf("a", "b"))),
            SimpleKSAnnotation("io.kotest.core.spec.Order", mapOf("value" to 3)),
            SimpleKSAnnotation("io.kotest.core.annotation.RequiresPlatform", mapOf("values" to listOf(jvm))),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """listOf(io.kotest.core.annotation.Ignored("100% ${'$'}{'${'$'}'}broken \"q\""), """ +
         """io.kotest.core.annotation.Tags("a", "b"), io.kotest.core.spec.Order(3), """ +
         """io.kotest.core.annotation.RequiresPlatform(io.kotest.common.Platform.JVM))"""
   }

   test("passes factories for the classes the engine instantiates from annotations") {
      val always = SimpleKSClassDeclaration("com.sksamuel.a.Always", classKind = ClassKind.OBJECT)
      val noConstructor = SimpleKSClassDeclaration("com.sksamuel.a.NeedsArgs")
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.ConditionalSpec",
         annotations = listOf(
            SimpleKSAnnotation("io.kotest.core.annotation.DisabledIf", mapOf("condition" to SimpleKSType(always))),
            SimpleKSAnnotation(
               "io.kotest.core.extensions.ApplyExtension",
               mapOf("extensions" to listOf(SimpleKSType(noConstructor))),
            ),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain "io.kotest.core.annotation.DisabledIf(com.sksamuel.a.Always::class)"
      file shouldContain "io.kotest.core.extensions.ApplyExtension(com.sksamuel.a.NeedsArgs::class)"
      file shouldContain "factories = mapOf<kotlin.reflect.KClass<*>, () -> Any>(com.sksamuel.a.Always::class to { com.sksamuel.a.Always })"
      file shouldNotContain "NeedsArgs::class to"
   }

   test("passes a factory for a class with a no-arg constructor, but not for inner or generic classes") {
      val plain = SimpleKSClassDeclaration("com.sksamuel.a.Plain", constructors = listOf(noArgConstructor()))
      val inner = SimpleKSClassDeclaration(
         "com.sksamuel.a.Outer.Inner",
         modifiers = setOf(Modifier.INNER),
         constructors = listOf(noArgConstructor()),
      )
      val generic = SimpleKSClassDeclaration(
         "com.sksamuel.a.Generic",
         constructors = listOf(noArgConstructor()),
         typeParameters = listOf(typeParameter()),
      )
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.FactorySpec",
         annotations = listOf(
            SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(plain))),
            SimpleKSAnnotation("io.kotest.core.annotation.DisabledIf", mapOf("condition" to SimpleKSType(inner))),
            SimpleKSAnnotation(
               "io.kotest.core.extensions.ApplyExtension",
               mapOf("extensions" to listOf(SimpleKSType(generic))),
            ),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain "com.sksamuel.a.Plain::class to { com.sksamuel.a.Plain() }"
      file shouldContain "io.kotest.core.annotation.DisabledIf(com.sksamuel.a.Outer.Inner::class)"
      file shouldContain "io.kotest.core.extensions.ApplyExtension(com.sksamuel.a.Generic::class)"
      file shouldNotContain "Inner::class to"
      file shouldNotContain "Generic::class to"
   }

   test("resolves type aliases of conditions and of annotations") {
      val condition = SimpleKSClassDeclaration("com.sksamuel.a.NeverCondition", constructors = listOf(noArgConstructor()))
      val conditionAlias = typeAlias("com.sksamuel.a.Never", typeAlias("com.sksamuel.a.NeverAlias", condition))
      val skip = typeAlias("com.sksamuel.a.Skip", SimpleKSClassDeclaration("io.kotest.core.annotation.Ignored"))
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.AliasSpec",
         annotations = listOf(
            SimpleKSAnnotation(
               SimpleKSClassDeclaration("io.kotest.core.annotation.EnabledIf"),
               mapOf("condition" to SimpleKSType(conditionAlias)),
            ),
            SimpleKSAnnotation(skip, mapOf("reason" to "aliased")),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain "io.kotest.core.annotation.EnabledIf(com.sksamuel.a.NeverCondition::class)"
      file shouldContain "com.sksamuel.a.NeverCondition::class to { com.sksamuel.a.NeverCondition() }"
      file shouldContain """io.kotest.core.annotation.Ignored("aliased")"""
   }

   test("uses the constructor with only the declared annotations when there is nothing else to pass") {
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.DeclaredOnlySpec",
         annotations = listOf(SimpleKSAnnotation("io.kotest.core.annotation.Isolate")),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.DeclaredOnlySpec", listOf(io.kotest.core.annotation.Isolate())),"""
   }

   test("escapes class names that are not valid Kotlin identifiers as is") {
      val keyword = SimpleKSClassDeclaration("com.sksamuel.when.object", classKind = ClassKind.OBJECT)
      val spaced = SimpleKSClassDeclaration("com.sksamuel.a.my condition", classKind = ClassKind.OBJECT)
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.EscapedSpec",
         annotations = listOf(
            SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(keyword))),
            SimpleKSAnnotation("io.kotest.core.annotation.DisabledIf", mapOf("condition" to SimpleKSType(spaced))),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain "io.kotest.core.annotation.EnabledIf(com.sksamuel.`when`.`object`::class)"
      file shouldContain "io.kotest.core.annotation.DisabledIf(com.sksamuel.a.`my condition`::class)"
      file shouldContain "com.sksamuel.`when`.`object`::class to { com.sksamuel.`when`.`object` }"
      file shouldContain "com.sksamuel.a.`my condition`::class to { com.sksamuel.a.`my condition` }"
   }

   test("captures meta-annotations") {
      val skip = SimpleKSClassDeclaration(
         "com.sksamuel.a.Skip",
         annotations = listOf(SimpleKSAnnotation("io.kotest.core.annotation.Ignored", mapOf("reason" to "meta"))),
      )
      val spec = SimpleKSClassDeclaration("com.sksamuel.a.MetaSpec", annotations = listOf(SimpleKSAnnotation(skip)))
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.MetaSpec", listOf(io.kotest.core.annotation.Ignored("meta"))"""
   }

   test("direct annotations come before those reached through other annotations, as on the JVM") {
      val never = SimpleKSClassDeclaration("com.sksamuel.a.Never")
      val always = SimpleKSClassDeclaration("com.sksamuel.a.Always", classKind = ClassKind.OBJECT)
      val composite = SimpleKSClassDeclaration(
         "com.sksamuel.a.NeverComposite",
         annotations = listOf(SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(never)))),
      )
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.PrecedenceSpec",
         annotations = listOf(
            SimpleKSAnnotation(composite),
            SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(always))),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.PrecedenceSpec", listOf(""" +
         """io.kotest.core.annotation.EnabledIf(com.sksamuel.a.Always::class), """ +
         """io.kotest.core.annotation.EnabledIf(com.sksamuel.a.Never::class))"""
   }

   test("captures @Tags passed as an argument to another annotation") {
      val composite = SimpleKSAnnotation(
         "com.sksamuel.a.Composite",
         mapOf("tags" to SimpleKSAnnotation("io.kotest.core.annotation.Tags", mapOf("values" to listOf("Foo")))),
      )
      val spec = SimpleKSClassDeclaration("com.sksamuel.a.CompositeSpec", annotations = listOf(composite))
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.CompositeSpec", listOf(io.kotest.core.annotation.Tags("Foo"))"""
      file shouldNotContain "Composite("
   }

   test("passes the annotations of superclasses separately") {
      val base = SimpleKSClassDeclaration(
         "com.sksamuel.a.BaseSpec",
         annotations = listOf(SimpleKSAnnotation("io.kotest.core.annotation.Tags", mapOf("values" to listOf("Slow")))),
      )
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.ChildSpec",
         supers = listOf(SimpleKSTypeReference(SimpleKSType(base))),
         annotationNames = listOf("io.kotest.core.annotation.Isolate"),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.ChildSpec", listOf(io.kotest.core.annotation.Isolate()), """ +
         """inheritedAnnotations = listOf(io.kotest.core.annotation.Tags("Slow")), """ +
         """factories = mapOf<kotlin.reflect.KClass<*>, () -> Any>())"""
   }

   test("skips annotations that reference internal classes of another module") {
      // compiled declarations have no source file; KSP cannot tell which module they come from
      val compiled = SimpleKSClassDeclaration("com.sksamuel.lib.InternalCondition", modifiers = setOf(Modifier.INTERNAL))
      val source = SimpleKSClassDeclaration(
         "com.sksamuel.a.SourceCondition",
         modifiers = setOf(Modifier.INTERNAL),
         containingFile = sourceFile(),
      )
      val specs = listOf(
         SimpleKSClassDeclaration(
            "com.sksamuel.a.CompiledInternalSpec",
            annotations = listOf(
               SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(compiled))),
            ),
         ),
         SimpleKSClassDeclaration(
            "com.sksamuel.a.SourceInternalSpec",
            annotations = listOf(
               SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(source))),
            ),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(specs, emptyList()).toString()

      file shouldNotContain "InternalCondition"
      file shouldContain """"com.sksamuel.a.SourceInternalSpec", listOf(io.kotest.core.annotation.EnabledIf(com.sksamuel.a.SourceCondition::class))"""
   }

   test("skips annotations that reference classes the generated code cannot see") {
      val hidden = SimpleKSClassDeclaration("com.sksamuel.a.Hidden", modifiers = setOf(Modifier.PRIVATE))
      val spec = SimpleKSClassDeclaration(
         "com.sksamuel.a.HiddenConditionSpec",
         annotations = listOf(
            SimpleKSAnnotation("io.kotest.core.annotation.EnabledIf", mapOf("condition" to SimpleKSType(hidden))),
            SimpleKSAnnotation("io.kotest.core.annotation.Isolate"),
         ),
      )
      val file = TestEngineGenerator(env()).createFileSpec(listOf(spec), emptyList()).toString()

      file shouldContain """"com.sksamuel.a.HiddenConditionSpec", listOf(io.kotest.core.annotation.Isolate())),"""
      file shouldNotContain "Hidden::class"
   }
})

private fun env() = SymbolProcessorEnvironment(
   options = emptyMap(),
   kotlinVersion = KotlinVersion.CURRENT,
   apiVersion = KotlinVersion.CURRENT,
   compilerVersion = KotlinVersion.CURRENT,
   codeGenerator = SimpleCodeGenerator(),
   logger = NoOpKSPLogger,
   platforms = listOf(DefaultJsPlatformInfo),
)

private fun sourceFile(): KSFile =
   Proxy.newProxyInstance(KSFile::class.java.classLoader, arrayOf(KSFile::class.java)) { _, _, _ -> null } as KSFile

/**
 * A public constructor without parameters.
 */
private fun noArgConstructor(): KSFunctionDeclaration =
   Proxy.newProxyInstance(KSFunctionDeclaration::class.java.classLoader, arrayOf(KSFunctionDeclaration::class.java)) { _, method, _ ->
      when (method.name) {
         "getSimpleName" -> SimpleKSName("<init>")
         "getModifiers" -> emptySet<Modifier>()
         "getParameters" -> emptyList<Any>()
         else -> null
      }
   } as KSFunctionDeclaration

private fun typeParameter(): KSTypeParameter =
   Proxy.newProxyInstance(KSTypeParameter::class.java.classLoader, arrayOf(KSTypeParameter::class.java)) { _, _, _ -> null }
      as KSTypeParameter

/**
 * A public type alias [name] for [target].
 */
private fun typeAlias(name: String, target: com.google.devtools.ksp.symbol.KSDeclaration): KSTypeAlias =
   Proxy.newProxyInstance(KSTypeAlias::class.java.classLoader, arrayOf(KSTypeAlias::class.java)) { _, method, _ ->
      when (method.name) {
         "getType" -> SimpleKSTypeReference(SimpleKSType(target))
         "getQualifiedName" -> SimpleKSName(name)
         "getSimpleName" -> SimpleKSName(name.substringAfterLast('.'))
         "getModifiers" -> emptySet<Modifier>()
         "getAnnotations" -> emptySequence<Any>()
         else -> null
      }
   } as KSTypeAlias
