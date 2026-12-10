package io.kotest.engine.spec

import io.kotest.common.reflection.annotation
import io.kotest.core.extensions.SpecExecutionOrderExtension
import io.kotest.core.spec.Order
import io.kotest.core.spec.SpecExecutionOrder
import io.kotest.core.spec.SpecRef
import io.kotest.engine.config.ProjectConfigResolver

/**
 * A [SpecExecutionOrderExtension] which uses the value of the given [SpecExecutionOrder] parameter
 * to delegate to a [SpecSorter] perform sorting.
 */
internal class DefaultSpecExecutionOrderExtension(
   private val projectConfigResolver: ProjectConfigResolver,
   private val randomTestCaseOrder: RandomTestCaseOrder = RandomTestCaseOrder(),
) : SpecExecutionOrderExtension {

   override fun sort(specs: List<SpecRef>): List<SpecRef> {
      return when (projectConfigResolver.specExecutionOrder()) {

         SpecExecutionOrder.Undefined -> {
            checkAnnotatedStatus(specs)
            specs
         }

         SpecExecutionOrder.Lexicographic -> LexicographicSpecSorter.sort(specs)
         SpecExecutionOrder.Annotated -> AnnotatedSpecSorter.sort(specs)
         SpecExecutionOrder.FailureFirst -> FailureFirstSorter.sort(specs)
         // the configured seed, else the run's fallback seed, which TestCaseOrder.Random also uses
         SpecExecutionOrder.Random ->
            randomTestCaseOrder.shuffleSpecs(specs, randomTestCaseOrder.seed(projectConfigResolver.randomOrderSeed()))
      }
   }

   /**
    * If any specs have @Order and SpecExecutionOrder.Undefined is the sort mode, throw an error.
    */
   private fun checkAnnotatedStatus(specs: List<SpecRef>) {
      val annotatedSpec = specs.find { it.kclass.annotation<Order>() != null }
      if (annotatedSpec != null) error("Spec ${annotatedSpec.kclass} is annotated with @Order but SpecExecutionOrder is using the default Undefined. In order for @Order to be used, you must configure the SpecExecutionOrder inside project configuration.")
   }
}
