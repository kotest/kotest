package com.sksamuel.kotest.framework.symbol.processor

import com.google.devtools.ksp.symbol.AnnotationUseSiteTarget
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSName
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSReferenceElement
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeArgument
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.KSTypeReference
import com.google.devtools.ksp.symbol.KSValueArgument
import com.google.devtools.ksp.symbol.KSVisitor
import com.google.devtools.ksp.symbol.Location
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.symbol.Origin

class SimpleKSName(private val name: String) : KSName {
   override fun asString(): String = name
   override fun getQualifier(): String {
      TODO("Not yet implemented")
   }

   override fun getShortName(): String {
      TODO("Not yet implemented")
   }

}

class SimpleKSClassDeclaration(
   className: String,
   supers: List<KSTypeReference> = emptyList(),
   override val modifiers: Set<Modifier> = emptySet(),
   annotationNames: List<String> = emptyList(),
   annotations: List<KSAnnotation> = emptyList(),
   override val classKind: ClassKind = ClassKind.CLASS,
   override val parentDeclaration: KSDeclaration? = null,
   override val containingFile: KSFile? = null,
   constructors: List<KSFunctionDeclaration> = emptyList(),
   override val typeParameters: List<KSTypeParameter> = emptyList(),
) : KSClassDeclaration {

   override val isCompanionObject: Boolean
      get() = TODO("Not yet implemented")
   override val primaryConstructor: KSFunctionDeclaration? = null

   override val superTypes: Sequence<KSTypeReference> = supers.asSequence()

   override fun asStarProjectedType(): KSType {
      TODO("Not yet implemented")
   }

   override fun asType(typeArguments: List<KSTypeArgument>): KSType {
      TODO("Not yet implemented")
   }

   override fun getAllFunctions(): Sequence<KSFunctionDeclaration> = emptySequence()

   override fun getAllProperties(): Sequence<KSPropertyDeclaration> {
      TODO("Not yet implemented")
   }

   override fun getSealedSubclasses(): Sequence<KSClassDeclaration> {
      TODO("Not yet implemented")
   }


   override val docString: String?
      get() = TODO("Not yet implemented")

   override val packageName: KSName = SimpleKSName(className.substringBeforeLast('.'))

   override val qualifiedName: KSName = SimpleKSName(className)

   override val simpleName: KSName = SimpleKSName(className.substringAfterLast('.'))

   override val location: Location
      get() = TODO("Not yet implemented")
   override val origin: Origin
      get() = TODO("Not yet implemented")
   override val parent: KSNode?
      get() = TODO("Not yet implemented")

   override fun <D, R> accept(visitor: KSVisitor<D, R>, data: D): R {
      TODO("Not yet implemented")
   }

   override val annotations: Sequence<KSAnnotation> =
      (annotationNames.map { SimpleKSAnnotation(it) } + annotations).asSequence()
   override val isActual: Boolean
      get() = TODO("Not yet implemented")
   override val isExpect: Boolean
      get() = TODO("Not yet implemented")

   override fun findActuals(): Sequence<KSDeclaration> {
      TODO("Not yet implemented")
   }

   override fun findExpects(): Sequence<KSDeclaration> {
      TODO("Not yet implemented")
   }

   override val declarations: Sequence<KSDeclaration> = constructors.asSequence()
}

class SimpleKSTypeReference(private val type: KSType) : KSTypeReference {

   override val element: KSReferenceElement?
      get() = TODO("Not yet implemented")

   override fun resolve(): KSType = type

   override val annotations: Sequence<KSAnnotation>
      get() = TODO("Not yet implemented")
   override val location: Location
      get() = TODO("Not yet implemented")
   override val origin: Origin
      get() = TODO("Not yet implemented")
   override val parent: KSNode?
      get() = TODO("Not yet implemented")

   override fun <D, R> accept(visitor: KSVisitor<D, R>, data: D): R {
      TODO("Not yet implemented")
   }

   override val modifiers: Set<Modifier>
      get() = TODO("Not yet implemented")
}

/**
 * An annotation of type [declaration], whose annotations are the meta-annotations, with [arguments] by name.
 */
class SimpleKSAnnotation(
   private val declaration: KSDeclaration,
   arguments: Map<String, Any?> = emptyMap(),
) : KSAnnotation {

   constructor(qualifiedName: String, arguments: Map<String, Any?> = emptyMap()) :
      this(SimpleKSClassDeclaration(qualifiedName), arguments)

   override val annotationType: KSTypeReference = SimpleKSTypeReference(SimpleKSType(declaration))
   override val shortName: KSName = SimpleKSName(declaration.simpleName.asString())
   override val arguments: List<KSValueArgument> = arguments.map { (name, value) -> SimpleKSValueArgument(name, value) }
   override val defaultArguments: List<KSValueArgument> = emptyList()
   override val useSiteTarget: AnnotationUseSiteTarget? = null
   override val location: Location
      get() = TODO("Not yet implemented")
   override val origin: Origin
      get() = TODO("Not yet implemented")
   override val parent: KSNode?
      get() = TODO("Not yet implemented")

   override fun <D, R> accept(visitor: KSVisitor<D, R>, data: D): R {
      TODO("Not yet implemented")
   }
}

class SimpleKSValueArgument(name: String, override val value: Any?) : KSValueArgument {
   override val name: KSName = SimpleKSName(name)
   override val isSpread: Boolean = false
   override val annotations: Sequence<KSAnnotation> = emptySequence()
   override val location: Location
      get() = TODO("Not yet implemented")
   override val origin: Origin
      get() = TODO("Not yet implemented")
   override val parent: KSNode?
      get() = TODO("Not yet implemented")

   override fun <D, R> accept(visitor: KSVisitor<D, R>, data: D): R {
      TODO("Not yet implemented")
   }
}
