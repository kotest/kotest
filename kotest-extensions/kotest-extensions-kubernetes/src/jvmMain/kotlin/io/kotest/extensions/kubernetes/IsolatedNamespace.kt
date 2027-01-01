package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.NamespaceBuilder
import io.fabric8.kubernetes.client.KubernetesClient
import io.kotest.core.listeners.AfterSpecListener
import io.kotest.core.listeners.BeforeSpecListener
import io.kotest.core.spec.Spec
import java.util.UUID

/**
 * Creates a Kubernetes namespace with a generated name before the spec runs, and
 * deletes it afterwards, so that each spec operates in its own isolated namespace.
 *
 * Register the returned instance on the spec to activate it, and read [name] to
 * target the namespace:
 *
 * ```
 * class MyOperatorSpec(client: KubernetesClient) : FreeSpec({
 *    val namespace = extension(isolatedNamespace(client))
 *
 *    "the operator reacts" {
 *       client.configMaps().inNamespace(namespace.name).withName("app").get()
 *    }
 * })
 * ```
 *
 * The namespace name is generated eagerly when this instance is constructed and is
 * derived from [prefix], which is sanitized to form a valid DNS-1123 label.
 */
class IsolatedNamespace internal constructor(
   private val client: KubernetesClient,
   prefix: String,
) : BeforeSpecListener, AfterSpecListener {

   val name: String = generateNamespaceName(prefix)

   override suspend fun beforeSpec(spec: Spec) {
      val namespace = NamespaceBuilder()
         .withNewMetadata()
         .withName(name)
         .endMetadata()
         .build()
      client.namespaces().resource(namespace).create()
   }

   override suspend fun afterSpec(spec: Spec) {
      client.namespaces().withName(name).delete()
   }

   private fun generateNamespaceName(prefix: String): String {
      val sanitized = prefix
         .lowercase()
         .map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }
         .joinToString("")
         .trim('-')
         .ifEmpty { "kotest" }
         .take(maxNamespaceNameLength - suffixLength)
      return "$sanitized-${UUID.randomUUID().toString().take(suffixLength)}"
   }
}

private const val suffixLength = 8
private const val maxNamespaceNameLength = 63

/**
 * Creates an [IsolatedNamespace] that gives the spec its own generated namespace
 * with the given [prefix]. Register it with `extension(...)` on the spec.
 */
fun isolatedNamespace(client: KubernetesClient, prefix: String = "kotest"): IsolatedNamespace =
   IsolatedNamespace(client, prefix)
