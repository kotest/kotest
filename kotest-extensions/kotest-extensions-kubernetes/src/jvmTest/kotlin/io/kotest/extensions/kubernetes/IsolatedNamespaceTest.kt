package io.kotest.extensions.kubernetes

import io.fabric8.kubernetes.api.model.Namespace
import io.fabric8.kubernetes.api.model.NamespaceList
import io.fabric8.kubernetes.client.KubernetesClient
import io.fabric8.kubernetes.client.dsl.NonNamespaceOperation
import io.fabric8.kubernetes.client.dsl.Resource
import io.kotest.core.spec.Spec
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldStartWith
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking

class IsolatedNamespaceTest : FreeSpec({

   fun client(): Triple<KubernetesClient, NonNamespaceOperation<Namespace, NamespaceList, Resource<Namespace>>, Resource<Namespace>> {
      val client = mockk<KubernetesClient>()
      val namespaces = mockk<NonNamespaceOperation<Namespace, NamespaceList, Resource<Namespace>>>()
      val resource = mockk<Resource<Namespace>>()
      every { client.namespaces() } returns namespaces
      every { namespaces.withName(any()) } returns resource
      return Triple(client, namespaces, resource)
   }

   "generates a valid namespace name derived from the prefix" {
      val (client, _, _) = client()
      val namespace = isolatedNamespace(client, prefix = "my-operator")

      namespace.name shouldStartWith "my-operator-"
      namespace.name shouldMatch "[a-z0-9-]+"
      namespace.name.length shouldBe 20
   }

   "sanitizes invalid prefix characters" {
      val (client, _, _) = client()
      val namespace = isolatedNamespace(client, prefix = "My Operator!")

      namespace.name shouldStartWith "my-operator-"
   }

   "falls back to the default prefix when nothing survives sanitization" {
      val (client, _, _) = client()
      val namespace = isolatedNamespace(client, prefix = "!!!")

      namespace.name shouldStartWith "kotest-"
   }

   "creates the namespace before the spec and deletes it afterwards" {
      val (client, namespaces, resource) = client()
      val captured = slot<Namespace>()
      every { namespaces.resource(capture(captured)) } returns resource
      every { resource.create() } answers { captured.captured }
      every { resource.delete() } returns emptyList()

      val namespace = isolatedNamespace(client, prefix = "isolated")
      val spec = mockk<Spec>()

      runBlocking { namespace.beforeSpec(spec) }
      captured.captured.metadata.name shouldBe namespace.name
      captured.captured.metadata.name shouldStartWith "isolated-"

      runBlocking { namespace.afterSpec(spec) }
   }
})
