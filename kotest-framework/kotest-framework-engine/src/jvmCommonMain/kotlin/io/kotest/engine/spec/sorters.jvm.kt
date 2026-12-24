package io.kotest.engine.spec

import io.kotest.core.spec.SpecRef
import io.kotest.common.reflection.bestName
import java.nio.file.Paths

// TODO Kotest 7: make internal like the expect declaration; public only to keep the JVM ABI
actual val FailureFirstSorter: SpecSorter = object : SpecSorter {

   private val path = Paths.get(".kotest").resolve("spec_failures")

   override fun sort(specs: List<SpecRef>): List<SpecRef> {
      // try to locate a folder called .kotest which should contain a file called spec_failures
      // each line in this file is a failed spec and they should run first
      // if the file doesn't exist then we just execute in Lexicographic order
      return if (path.toFile().exists()) {
         val classnames = path.toFile().readLines()
         specs.sortedWith { a, b ->
            val afailed = classnames.contains(a.kclass.qualifiedName)
            val bfailed = classnames.contains(b.kclass.qualifiedName)
            when {
               afailed && !bfailed -> -1
               !afailed && bfailed -> 1
               else -> a.kclass.bestName().compareTo(b.kclass.bestName())
            }
         }
      } else {
         LexicographicSpecSorter.sort(specs)
      }
   }
}

// TODO Kotest 7: make internal like the expect declaration; public only to keep the JVM ABI
actual val AnnotatedSpecSorter: SpecSorter = OrderAnnotationSpecSorter
