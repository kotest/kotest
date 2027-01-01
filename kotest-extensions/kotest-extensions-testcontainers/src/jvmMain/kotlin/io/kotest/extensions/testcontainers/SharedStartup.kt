package io.kotest.extensions.testcontainers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs a blocking [start] at most once, for a resource that is shared by specs that may run concurrently.
 *
 * Callers that arrive while [start] is in progress suspend until it has completed, instead of blocking a thread,
 * and only ever see the value once [start] has returned. If [start] throws, the next caller tries again.
 *
 * [start] runs on [Dispatchers.IO], so it never occupies a thread of the dispatcher the specs run on. It is not
 * interrupted when the caller that started it is cancelled, as an interrupted start could leave the shared resource
 * half started for every other spec: the value is still recorded, and the cancelled caller is resumed with the
 * cancellation once [start] has returned.
 */
internal class SharedStartup<CONFIG, V : Any>(private val start: (CONFIG.() -> Unit) -> V) {

   private val mutex = Mutex()

   @Volatile
   private var value: V? = null

   @Volatile
   var attempted: Boolean = false
      private set

   // the configure block of the first install, which is the one applied when the resource is started
   private val configure = AtomicReference<CONFIG.() -> Unit>(null)

   /**
    * Records the configure block of an install. Only the first install's block is kept.
    */
   fun register(configure: CONFIG.() -> Unit) {
      this.configure.compareAndSet(null, configure)
   }

   suspend fun get(): V {
      value?.let { return it }
      return mutex.withLock {
         value ?: withContext(Dispatchers.IO) {
            attempted = true
            start(configure.get() ?: {}).also { value = it }
         }
      }
   }

   /**
    * Returns the value if [start] has completed, without starting it.
    */
   fun getOrNull(): V? = value
}
