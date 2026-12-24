package io.kotest.framework.symbol.processor

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.getConstructors
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSValueArgument
import com.google.devtools.ksp.symbol.Modifier
import com.squareup.kotlinpoet.CodeBlock

/**
 * Spec annotations that the engine reads at runtime. Platforms without reflection (JS, Wasm and Native)
 * cannot read them, so the generated code passes them to `io.kotest.core.spec.SpecRef.Function`.
 */
private val CAPTURED_ANNOTATIONS = setOf(
   "io.kotest.core.annotation.DisabledIf",
   "io.kotest.core.annotation.DisplayName",
   "io.kotest.core.annotation.DoNotDiscover",
   "io.kotest.core.annotation.DoNotParallelize",
   "io.kotest.core.annotation.EnabledIf",
   "io.kotest.core.annotation.Ignored",
   "io.kotest.core.annotation.Isolate",
   "io.kotest.core.annotation.Parallel",
   "io.kotest.core.annotation.RequiresPlatform",
   "io.kotest.core.annotation.RequiresTag",
   "io.kotest.core.annotation.Tags",
   "io.kotest.core.extensions.ApplyExtension",
   "io.kotest.core.spec.Order",
)

private const val TAGS = "io.kotest.core.annotation.Tags"

/**
 * Captured annotations whose class arguments the engine instantiates, eg the condition of an `@EnabledIf`.
 * There is no reflective instantiation on non-JVM platforms, so the generated code passes a factory for each.
 */
private val INSTANTIATED_CLASS_ARGUMENTS = setOf(
   "io.kotest.core.annotation.DisabledIf",
   "io.kotest.core.annotation.EnabledIf",
   "io.kotest.core.extensions.ApplyExtension",
)

/**
 * The annotations of a spec, rendered as Kotlin code that creates them, to pass to `SpecRef.Function`.
 */
internal data class CapturedSpecAnnotations(
   val declared: List<String>,
   val inherited: List<String>,
   val factories: List<String>,
) {

   /**
    * Returns the extra `SpecRef.Function` constructor arguments, including the leading comma,
    * or an empty string if there are no annotations to pass.
    *
    * When there are only declared annotations, this uses the constructor that takes just those, which
    * engines from Kotest 6.3 also have.
    */
   fun arguments(): String {
      if (declared.isEmpty() && inherited.isEmpty() && factories.isEmpty()) return ""
      val annotations = ", listOf(${declared.joinToString(", ")})"
      if (inherited.isEmpty() && factories.isEmpty()) return annotations
      return annotations +
         ", inheritedAnnotations = listOf(${inherited.joinToString(", ")})" +
         ", factories = mapOf<kotlin.reflect.KClass<*>, () -> Any>(${factories.joinToString(", ")})"
   }
}

/**
 * Captures the annotations of a spec that the engine needs at runtime, see [CAPTURED_ANNOTATIONS],
 * and renders them as code. This mirrors how the engine searches annotations on the JVM:
 *
 * - meta-annotations are included, ie captured annotations found on the spec's other annotations;
 * - `@Tags` passed as an argument to another annotation, eg `@Composite(Tags("Foo"))`, is included, as the
 *   engine's tag lookup on the JVM reads those too;
 * - annotations on superclasses and interfaces are captured separately, as the engine only uses them for
 *   some annotations, eg `@EnabledIf`, or when tag inheritance is enabled for `@Tags`.
 *
 * An annotation that cannot be rendered, eg because it references a private class, is skipped with a warning.
 */
internal class SpecAnnotationCapture(private val logger: KSPLogger) {

   private val factories = linkedSetOf<String>()

   fun capture(spec: KSClassDeclaration): CapturedSpecAnnotations {
      val declared = collect(spec.annotations, spec, emptySet())
      val inherited = spec.getAllSuperTypes()
         .mapNotNull { it.declaration as? KSClassDeclaration }
         .flatMap { collect(it.annotations, spec, emptySet()) }
         .toList()
      return CapturedSpecAnnotations(declared, inherited, factories.toList())
   }

   /**
    * Like JVM reflection, returns the annotations at this level first, then those found on their annotation
    * classes, so a direct annotation takes precedence over the same annotation reached through another one.
    */
   private fun collect(
      annotations: Sequence<KSAnnotation>,
      spec: KSClassDeclaration,
      visited: Set<String>,
   ): List<String> {
      val resolved = annotations.mapNotNull { annotation ->
         val declaration = annotation.annotationType.resolve().declaration.unaliased()
         val fqn = declaration.qualifiedName?.asString()
         if (fqn == null || fqn in visited) null else Triple(annotation, declaration, fqn)
      }.toList()
      // the kotlin annotations (eg @Target) cannot carry kotest annotations, so skip looking inside them
      val custom = resolved.filter { (_, _, fqn) -> fqn !in CAPTURED_ANNOTATIONS && !fqn.startsWith("kotlin.") }
      val direct = resolved.flatMap { (annotation, _, fqn) ->
         when {
            fqn in CAPTURED_ANNOTATIONS -> listOfNotNull(render(fqn, annotation, spec))
            fqn.startsWith("kotlin.") -> emptyList()
            // a custom annotation may pass @Tags as an argument
            else -> nestedTags(annotation, spec)
         }
      }
      val composed = custom.flatMap { (_, declaration, fqn) -> collect(declaration.annotations, spec, visited + fqn) }
      return direct + composed
   }

   private fun nestedTags(annotation: KSAnnotation, spec: KSClassDeclaration): List<String> =
      annotation.arguments
         .mapNotNull { it.value as? KSAnnotation }
         .filter { it.annotationType.resolve().declaration.unaliased().qualifiedName?.asString() == TAGS }
         .mapNotNull { render(TAGS, it, spec) }

   private fun render(fqn: String, annotation: KSAnnotation, spec: KSClassDeclaration): String? {
      val instantiated = fqn in INSTANTIATED_CLASS_ARGUMENTS
      return try {
         val arguments = renderArguments(annotation, instantiated)
         "$fqn($arguments)"
      } catch (e: UnsupportedArgumentException) {
         logger.warn(
            "Kotest cannot pass @${fqn.substringAfterLast('.')} to the engine on this platform, so it will be ignored: ${e.message}",
            spec,
         )
         null
      }
   }

   /**
    * Renders the arguments in parameter order. A vararg parameter is passed as its elements,
    * and parameters after it are passed by name.
    */
   private fun renderArguments(annotation: KSAnnotation, instantiated: Boolean): String {
      val declaration = annotation.annotationType.resolve().declaration.unaliased() as? KSClassDeclaration
      val parameters = declaration?.primaryConstructor?.parameters
      if (parameters == null) {
         // without the parameters, assume lists are varargs, as they are in all the captured annotations
         return annotation.arguments.flatMap { argument ->
            val value = argument.value
            if (value is List<*>) value.map { renderValue(it, instantiated) } else listOf(renderValue(value, instantiated))
         }.joinToString(", ")
      }
      val byName = annotation.arguments.associateBy { it.name?.asString() }
      var named = false
      return parameters.mapNotNull { parameter ->
         val name = parameter.name?.asString()
         val argument: KSValueArgument = byName[name] ?: return@mapNotNull null
         if (parameter.isVararg) {
            named = true
            val values = argument.value as? List<*> ?: listOf(argument.value)
            values.joinToString(", ") { renderValue(it, instantiated) }.ifEmpty { null }
         } else {
            val value = renderValue(argument.value, instantiated)
            if (named) "$name = $value" else value
         }
      }.joinToString(", ")
   }

   private fun renderValue(value: Any?, instantiated: Boolean): String = when (value) {
      null -> "null"
      is String -> CodeBlock.of("%S", value).toString()
      is Boolean, is Int, is Short, is Byte -> value.toString()
      is Long -> "${value}L"
      is Float -> "${value}f"
      is Double -> value.toString()
      is Char -> "'\\u%04x'".format(value.code)
      is KSType -> renderType(value.declaration.unaliased(), instantiated)
      // KSP2 passes enum entries as their declaration
      is KSClassDeclaration -> renderType(value, instantiated)
      is KSAnnotation -> {
         val fqn = value.annotationType.resolve().declaration.unaliased().qualifiedName?.asString()
            ?: throw UnsupportedArgumentException("annotation argument without a name")
         "$fqn(${renderArguments(value, instantiated = false)})"
      }
      is List<*> -> "arrayOf(${value.joinToString(", ") { renderValue(it, instantiated) }})"
      else -> throw UnsupportedArgumentException("unsupported argument $value")
   }

   private fun renderType(declaration: KSDeclaration, instantiated: Boolean): String {
      val fqn = declaration.qualifiedName?.asString()
         ?: throw UnsupportedArgumentException("${declaration.simpleName.asString()} has no qualified name")
      // KSP cannot read the modifiers of an enum entry, which has the visibility of its enum class anyway
      val isEnumEntry = declaration is KSClassDeclaration && declaration.classKind == ClassKind.ENUM_ENTRY
      val visibilityOwner = if (isEnumEntry) declaration.parentDeclaration else declaration
      if (visibilityOwner != null && !isAccessible(visibilityOwner)) {
         throw UnsupportedArgumentException(
            "$fqn is not visible to the generated code. Make it public if it is private, " +
               "or internal and declared outside this source set (eg in the main source set)."
         )
      }
      val name = escaped(fqn)
      if (isEnumEntry) return name
      if (instantiated && declaration is KSClassDeclaration) factory(declaration, name)?.let { factories.add(it) }
      return "$name::class"
   }

   /**
    * Escapes each segment of [fqn] that is not a valid Kotlin identifier as is, eg a keyword such as `when`,
    * or a backticked name with spaces.
    */
   private fun escaped(fqn: String): String = fqn.split('.').joinToString(".") { CodeBlock.of("%N", it).toString() }

   /**
    * Returns code for a factory of [declaration], referenced by its escaped [name], or null if it cannot be
    * created without arguments, in which case the engine fails the same way it does on the JVM.
    *
    * An inner class needs an instance of its outer class, and the type arguments of a generic class cannot be
    * inferred, so `Name()` would not compile for either.
    */
   private fun factory(declaration: KSClassDeclaration, name: String): String? = when {
      declaration.classKind == ClassKind.OBJECT -> "$name::class to { $name }"
      declaration.classKind != ClassKind.CLASS -> null
      Modifier.ABSTRACT in declaration.modifiers || Modifier.SEALED in declaration.modifiers -> null
      Modifier.INNER in declaration.modifiers || declaration.typeParameters.isNotEmpty() -> null
      declaration.getConstructors().any { constructor ->
         isAccessible(constructor) && constructor.parameters.all { it.hasDefault }
      } -> "$name::class to { $name() }"
      else -> null
   }

   /**
    * The generated code lives in its own file, so it cannot reference private declarations,
    * or declarations nested in private ones.
    *
    * Nor can it reference internal declarations of another module. KSP cannot tell which module a compiled
    * declaration comes from, so every internal declaration without a source file in this compilation is
    * treated as inaccessible. That includes the internal declarations of the main source set, which tests
    * could see, as KSP cannot tell those apart from a dependency's.
    */
   private fun isAccessible(declaration: KSDeclaration): Boolean {
      if (Modifier.PRIVATE in declaration.modifiers || Modifier.PROTECTED in declaration.modifiers) return false
      if (Modifier.INTERNAL in declaration.modifiers && declaration.containingFile == null) return false
      val parent = declaration.parentDeclaration ?: return true
      return isAccessible(parent)
   }

   /**
    * Returns the declaration a type alias stands for, following aliases of aliases, eg the condition class
    * of `@EnabledIf(Alias::class)`, or this declaration if it is not an alias.
    */
   private tailrec fun KSDeclaration.unaliased(): KSDeclaration =
      if (this is KSTypeAlias) type.resolve().declaration.unaliased() else this

   private class UnsupportedArgumentException(message: String) : RuntimeException(message)
}
