package io.kotest.core.spec

import io.kotest.core.extensions.Extension
import kotlinx.coroutines.sync.Mutex
import kotlin.js.JsName

abstract class Extendable {

   // the registered extensions
   @JsName("_extensions_js")
   private var _extensions = emptyList<Extension>()

   // Guards read-modify-write cycles over [_extensions] performed at execution time, where
   // registrations can happen concurrently (for example, ContainerScope.include when tests
   // run under a concurrent TestExecutionMode). Extension registrations that happen while a
   // spec is constructed remain single-threaded and do not need this lock.
   internal val extensionsMutex = Mutex()

   /**
    * Register one or more [Extension]s directly on this class.
    */
   fun extensions(extensions: List<Extension>) {
      _extensions = _extensions + extensions
   }

   /**
    * Returns any [Extension] instances registered directly on this class.
    */
   fun extensions(): List<Extension> {
      return _extensions.toList()
   }

   /**
    * Register a single [Extension] of type T and return that extension.
    */
   fun <T : Extension> extension(extension: T): T {
      extensions(extension)
      return extension
   }

   /**
    * Registers one or more [Extension]s.
    */
   fun extensions(vararg extensions: Extension) {
      require(extensions.isNotEmpty()) { "Cannot register empty list of extensions" }
      extensions(extensions.toList())
   }
}
