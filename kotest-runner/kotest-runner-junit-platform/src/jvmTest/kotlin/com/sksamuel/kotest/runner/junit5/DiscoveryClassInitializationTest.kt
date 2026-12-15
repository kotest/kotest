package com.sksamuel.kotest.runner.junit5

import io.kotest.core.annotation.DoNotDiscover
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.shouldBe
import io.kotest.runner.junit.platform.KotestJunitPlatformTestEngine
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.discovery.DiscoverySelectors
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder

private var objectSpecInitialized = false

// @DoNotDiscover so that this module's own test run never creates it either
@DoNotDiscover
private object InitTrackingObjectSpec : FunSpec() {
   init {
      objectSpecInitialized = true
   }
}

class DiscoveryClassInitializationTest : FunSpec({

   test("discovery does not initialize spec classes, so object specs are not created before the engine decides to run them") {
      val req = LauncherDiscoveryRequestBuilder.request()
         .selectors(DiscoverySelectors.selectClass(InitTrackingObjectSpec::class.java.name))
         .build()
      val descriptor = KotestJunitPlatformTestEngine()
         .discover(req, UniqueId.forEngine(KotestJunitPlatformTestEngine.ENGINE_ID))
      descriptor.specs.map { it.fqn } shouldBe listOf(InitTrackingObjectSpec::class.java.name)
      objectSpecInitialized.shouldBeFalse()
   }
})
