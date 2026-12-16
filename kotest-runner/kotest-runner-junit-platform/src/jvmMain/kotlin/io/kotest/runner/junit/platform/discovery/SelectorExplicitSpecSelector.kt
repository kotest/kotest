package io.kotest.runner.junit.platform.discovery

import io.kotest.core.descriptors.Descriptor
import io.kotest.engine.extensions.filter.ExplicitSpecSelector
import org.junit.platform.engine.DiscoveryFilter
import org.junit.platform.engine.DiscoverySelector
import org.junit.platform.engine.EngineDiscoveryRequest
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.discovery.ClassSelector

/**
 * An [ExplicitSpecSelector] derived from the JUnit discovery selectors, for launchers that select
 * specs without going through Gradle's `--tests` filter.
 *
 * A spec is explicitly selected when:
 *
 * - a [org.junit.platform.engine.discovery.UniqueIdSelector] points at the spec or a test inside it.
 *   This is how IntelliJ's "Rerun Failed Tests" and the Gradle test-retry plugin select tests.
 *
 * - IntelliJ's own JUnit runner (not Gradle) runs a single class. IntelliJ builds that request with exactly
 *   one [ClassSelector] and no discovery filters, whereas package, directory and pattern runs add
 *   package/class name filters or use other selectors. Gradle sends a bare [ClassSelector] for every class
 *   in the test source set, so a lone [ClassSelector] is only trusted when IntelliJ's runner is present.
 */
internal class SelectorExplicitSpecSelector(private val fqns: Set<String>) : ExplicitSpecSelector {

   override fun isExplicitlySelected(spec: Descriptor.SpecDescriptor): Boolean = spec.id.value in fqns

   companion object {

      // the entry point of IntelliJ's JUnit runner, which is only on the classpath when IntelliJ runs tests itself
      private const val INTELLIJ_JUNIT_STARTER = "com.intellij.rt.junit.JUnitStarter"

      fun from(
         engineId: UniqueId,
         request: EngineDiscoveryRequest,
         isIntellijJUnitRunner: () -> Boolean = ::intellijJUnitRunnerPresent,
      ): SelectorExplicitSpecSelector {
         val fromUniqueIds = Discovery.convertUniqueIdsToClassSelectors(engineId, request).map { it.className }
         return SelectorExplicitSpecSelector((fromUniqueIds + intellijSingleClass(request, isIntellijJUnitRunner)).toSet())
      }

      private fun intellijSingleClass(request: EngineDiscoveryRequest, isIntellijJUnitRunner: () -> Boolean): List<String> {
         val selectors = request.getSelectorsByType(DiscoverySelector::class.java)
         val selector = selectors.singleOrNull() as? ClassSelector ?: return emptyList()
         if (request.getFiltersByType(DiscoveryFilter::class.java).isNotEmpty()) return emptyList()
         return if (isIntellijJUnitRunner()) listOf(selector.className) else emptyList()
      }

      private fun intellijJUnitRunnerPresent(): Boolean =
         runCatching { Class.forName(INTELLIJ_JUNIT_STARTER, false, ClassLoader.getSystemClassLoader()) }.isSuccess
   }
}
