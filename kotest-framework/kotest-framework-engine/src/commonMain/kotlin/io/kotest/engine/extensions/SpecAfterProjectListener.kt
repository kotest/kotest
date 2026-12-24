package io.kotest.engine.extensions

import io.kotest.core.listeners.AfterProjectListener
import io.kotest.core.listeners.ContextAwareListener

/**
 * Promotes the [AfterProjectListener] callback of an extension registered on a spec, eg through `install` or
 * `@ApplyExtension`, to the project, without promoting the rest of the extension.
 *
 * An extension registered on a spec often implements other listeners too, such as `BeforeSpecListener`, which must
 * only apply to the specs that registered it. Adding the extension itself to the global [ExtensionRegistry] would
 * apply them to every spec, so only this wrapper is added.
 *
 * The same extension instance is often registered by many specs (eg a project-scoped container extension stored in a
 * top level val), so [ProjectExtensions.afterProject] invokes each [delegate] once.
 */
internal class SpecAfterProjectListener(
   val delegate: AfterProjectListener,
   override val context: String?,
) : AfterProjectListener, ContextAwareListener {
   override suspend fun afterProject() {
      delegate.afterProject()
   }
}

/**
 * Returns the listener whose callback is invoked, unwrapping a [SpecAfterProjectListener].
 */
internal fun AfterProjectListener.unwrapSpecListener(): AfterProjectListener =
   if (this is SpecAfterProjectListener) delegate else this

/**
 * Adds the afterProject callback of a [listener] registered on the spec [specName] to the project, see
 * [SpecAfterProjectListener].
 *
 * A listener already added, by this or another spec, is skipped. Only listeners added here count, as the listener
 * itself can also be in the registry just for the duration of a spec. Specs are executed concurrently, so two specs
 * can still both add the same instance; [ProjectExtensions.afterProject] invokes each instance once regardless.
 */
internal fun ExtensionRegistry.addSpecAfterProjectListener(listener: AfterProjectListener, specName: String) {
   val added = all().any { it is SpecAfterProjectListener && it.delegate === listener }
   if (!added) add(SpecAfterProjectListener(listener, specName))
}
