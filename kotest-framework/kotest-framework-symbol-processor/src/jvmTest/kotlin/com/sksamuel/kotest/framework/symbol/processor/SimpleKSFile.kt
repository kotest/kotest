package com.sksamuel.kotest.framework.symbol.processor

import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSName
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSVisitor
import com.google.devtools.ksp.symbol.Location
import com.google.devtools.ksp.symbol.Origin

class SimpleKSFile(override val fileName: String) : KSFile {

   override val filePath: String
      get() = TODO("Not yet implemented")
   override val packageName: KSName
      get() = TODO("Not yet implemented")
   override val declarations: Sequence<KSDeclaration>
      get() = TODO("Not yet implemented")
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
}
