---
id: kubernetes
title: Kubernetes
sidebar_label: Kubernetes
slug: kubernetes.html
---

## Kubernetes

[Fabric8 Kubernetes Client](https://github.com/fabric8io/kubernetes-client) is a popular Java client for the
Kubernetes API. Kotest provides a module `kotest-extensions-kubernetes` with matchers over fabric8 resource types
(Pod, Deployment, Service, ConfigMap, ...) and helpers for isolated test namespaces, which is convenient when
testing Kubernetes operators.

[<img src="https://img.shields.io/maven-central/v/io.kotest/kotest-extensions-kubernetes.svg?label=latest%20release"/>](https://central.sonatype.com/artifact/io.kotest/kotest-extensions-kubernetes)

To begin, add the following dependency to your build:

```
io.kotest:kotest-extensions-kubernetes:${kotestVersion}
```

:::note
The module depends on `io.fabric8:kubernetes-client-api` only. Bring your own client implementation
(`io.fabric8:kubernetes-client`) and configure it as usual.
:::

Having this dependency in the classpath brings the matchers and extensions into scope via the
`io.kotest.extensions.kubernetes` package.

### Metadata matchers

Metadata matchers operate on `ObjectMeta`, and compose onto whole resources through `haveMetadata`:

```kotlin
import io.kotest.extensions.kubernetes.*

configMap.metadata should haveName("app")
configMap.metadata should haveNamespace("default")
configMap.metadata should haveNamespacedName("default/app")
configMap.metadata should haveOwnerReferences(ownerReference)

configMap should haveMetadata(haveName("app"))

configMap should haveMetadata {
   name shouldBe "app"
   labels should containKey("team")
}
```

### Spec and status matchers

`haveSpec` and `haveStatus` take a matcher for the resource's spec or status, read through the resource's
JavaBean accessor:

```kotlin
pod should haveSpec(haveContainerImage("app:1.0"))
pod should haveStatus(havePhase("Running"))
```

### Structural diff matcher

`haveNoDiffTo` compares two resources field by field and reports only the fields that differ. Transformers
are applied to both resources before comparing, which allows server-managed fields to be ignored:

```kotlin
client.resource(configMap).shouldEventually(haveNoDiffTo(expected, ignoreGeneratedFields()))
```

Built-in transformers are `ignoreGeneratedFields()` (uid, resourceVersion, timestamps, generation,
managedFields), `ignoreStatus()` and `ignore(vararg paths)` for arbitrary dot separated paths.

### Watch matchers

`shouldEventually` polls the live resource until the matcher passes, and `shouldEventuallyNot` polls until it
no longer passes. They are useful to wait for an operator to converge a resource to its desired state.

```kotlin
client.resource(pod).shouldEventually(haveStatus(havePhase("Running")), timeout = 30.seconds)
```

`awaitWatchEvent` starts a watch and waits until an event of the given type (optionally with a matching
resource) is received:

```kotlin
awaitWatchEvent(Watcher.Action.MODIFIED, 30.seconds) { watcher ->
   client.pods().inNamespace(namespace.name).watch(watcher)
}
```

### Isolated namespaces

`isolatedNamespace` creates a namespace with a generated name before each spec and deletes it afterwards.
Register it on the spec with `extension(...)` and read the `name` property to target it:

```kotlin
class MyOperatorSpec(private val client: KubernetesClient) : FreeSpec({
   val namespace = extension(isolatedNamespace(client))

   "the operator creates the config map" {
      client.configMaps().inNamespace(namespace.name).withName("app").get()
   }
})
```
