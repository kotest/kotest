package io.kotest.engine.extensions.filter

import io.kotest.common.KotestInternal
import io.kotest.core.descriptors.Descriptor
import io.kotest.core.extensions.Extension

/**
 * An [Extension] that reports whether a spec was selected explicitly by name, as opposed to being
 * picked up by discovery or a wildcard/package pattern.
 *
 * Implemented by the include filters of each runner (Gradle `--tests`, the `KOTEST_INCLUDE_PATTERN`
 * env var, the launcher `--include` arg) and used to decide whether a spec annotated with
 * [io.kotest.core.annotation.DoNotDiscover] should run.
 */
@KotestInternal
interface ExplicitSpecSelector : Extension {

   /**
    * Returns true if [spec] was named explicitly by its fully qualified class name,
    * optionally followed by a test path.
    */
   fun isExplicitlySelected(spec: Descriptor.SpecDescriptor): Boolean
}
