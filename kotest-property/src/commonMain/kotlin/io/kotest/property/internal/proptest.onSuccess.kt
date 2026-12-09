@file:OptIn(ExperimentalKotest::class)

package io.kotest.property.internal

import io.kotest.common.ExperimentalKotest
import io.kotest.property.PropertyContext
import io.kotest.property.checkMaxDiscards
import io.kotest.property.classifications.outputClassifications
import io.kotest.property.seed.PropertySeeds
import io.kotest.property.seed.clearFailedSeed
import io.kotest.property.statistics.outputStatistics

internal suspend fun PropertyContext.onSuccess(
   args: Int,
   seeds: PropertySeeds,
) {
   outputStatistics(this, args, true)
   outputClassifications(args, config, seeds.derivedSeed)
   checkMinSuccess(config, seeds)
   checkMaxDiscards()
   clearFailedSeed()
}
