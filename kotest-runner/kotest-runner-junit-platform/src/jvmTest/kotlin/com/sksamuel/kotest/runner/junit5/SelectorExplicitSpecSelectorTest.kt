package com.sksamuel.kotest.runner.junit5

import io.kotest.core.descriptors.Descriptor
import io.kotest.core.descriptors.DescriptorId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.runner.junit.platform.KotestJunitPlatformTestEngine
import io.kotest.runner.junit.platform.Segment
import io.kotest.runner.junit.platform.discovery.SelectorExplicitSpecSelector
import org.junit.platform.engine.DiscoverySelector
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.discovery.ClassNameFilter
import org.junit.platform.engine.discovery.DiscoverySelectors
import org.junit.platform.engine.discovery.PackageNameFilter
import org.junit.platform.launcher.LauncherDiscoveryRequest
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder

class SelectorExplicitSpecSelectorTest : FunSpec({

   val engineId = UniqueId.forEngine(KotestJunitPlatformTestEngine.ENGINE_ID)
   val fqn = "com.example.HeavySpec"
   val spec = Descriptor.SpecDescriptor(DescriptorId(fqn))

   fun request(vararg selectors: DiscoverySelector): LauncherDiscoveryRequestBuilder =
      LauncherDiscoveryRequestBuilder.request().selectors(*selectors)

   fun selected(request: LauncherDiscoveryRequest, intellij: Boolean): Boolean =
      SelectorExplicitSpecSelector.from(engineId, request) { intellij }.isExplicitlySelected(spec)

   test("IntelliJ running a single class selects that spec explicitly") {
      selected(request(DiscoverySelectors.selectClass(fqn)).build(), intellij = true).shouldBeTrue()
   }

   test("a single class selector outside IntelliJ's runner does not select the spec, as Gradle sends one per class") {
      selected(request(DiscoverySelectors.selectClass(fqn)).build(), intellij = false).shouldBeFalse()
   }

   test("IntelliJ running several classes does not select the spec explicitly") {
      selected(
         request(DiscoverySelectors.selectClass(fqn), DiscoverySelectors.selectClass("com.example.OtherSpec")).build(),
         intellij = true,
      ).shouldBeFalse()
   }

   test("IntelliJ package and pattern runs, which add name filters, do not select the spec explicitly") {
      selected(
         request(DiscoverySelectors.selectClass(fqn)).filters(PackageNameFilter.includePackageNames("com.example")).build(),
         intellij = true,
      ).shouldBeFalse()
      selected(
         request(DiscoverySelectors.selectClass(fqn)).filters(ClassNameFilter.includeClassNamePatterns(".*Spec")).build(),
         intellij = true,
      ).shouldBeFalse()
   }

   test("a unique id selector for the spec or a test inside it selects the spec explicitly") {
      val specId = engineId.append(Segment.Spec.value, fqn)
      selected(request(DiscoverySelectors.selectUniqueId(specId)).build(), intellij = false).shouldBeTrue()
      selected(
         request(DiscoverySelectors.selectUniqueId(specId.append(Segment.Test.value, "a test"))).build(),
         intellij = false,
      ).shouldBeTrue()
   }

   test("a unique id selector for another spec or engine does not select the spec") {
      selected(
         request(DiscoverySelectors.selectUniqueId(engineId.append(Segment.Spec.value, "com.example.OtherSpec"))).build(),
         intellij = false,
      ).shouldBeFalse()
      selected(
         request(DiscoverySelectors.selectUniqueId(UniqueId.forEngine("junit-jupiter").append(Segment.Spec.value, fqn))).build(),
         intellij = false,
      ).shouldBeFalse()
   }
})
