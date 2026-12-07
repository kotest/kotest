package io.kotest.core.descriptors

import io.kotest.common.ExperimentalKotest
import io.kotest.common.KotestInternal
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

data class DescriptorPath(val value: String)

/**
 * Puts the path of the executing test into the coroutine context. A new element is created each
 * time a test is executed.
 */
@ExperimentalKotest
@OptIn(ExperimentalAtomicApi::class)
class DescriptorPathContextElement(
   val path: DescriptorPath,
) : AbstractCoroutineContextElement(Key) {
   companion object Key : CoroutineContext.Key<DescriptorPathContextElement>

   private val propertyTests = AtomicInt(0)

   /**
    * Returns the position of the next property test run in this execution of the test, starting at 0,
    * so property tests can derive distinct seeds from the test's [path].
    */
   @KotestInternal
   fun nextPropertyTestIndex(): Int = propertyTests.fetchAndIncrement()
}
