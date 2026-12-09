package io.kotest.engine.spec

import io.kotest.core.descriptors.Descriptor
import io.kotest.core.descriptors.DescriptorId
import io.kotest.core.descriptors.toDescriptor
import io.kotest.core.factory.FactoryId
import io.kotest.core.names.TestName
import io.kotest.core.names.TestNameBuilder
import io.kotest.core.source.SourceRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.TestXMethod
import io.kotest.core.test.AssertionMode
import io.kotest.core.test.Enabled
import io.kotest.core.test.NestedTest
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestCaseSeverityLevel
import io.kotest.core.test.TestType
import io.kotest.core.test.config.TestConfig
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

class MaterializerTest : FunSpec({

   val self = this

   test("common parent names should be differentiated with a dash") {

      val parent = TestCase(
         descriptor = Descriptor.TestDescriptor(
            parent = MaterializerTest::class.toDescriptor(),
            id = DescriptorId(value = "quidam")
         ),
         name = TestName(
            name = "prefix",
            focus = false,
            bang = false,
            prefix = null,
            suffix = null,
            defaultAffixes = false,
         ),
         spec = self,
         test = {},
         source = SourceRef.None,
         type = TestType.Test,
         config = TestConfig(
            enabledOrReasonIf = { Enabled.enabled },
            invocations = 3075,
            timeout = 10.seconds,
            invocationTimeout = 10.seconds,
            tags = setOf(),
            extensions = listOf(),
            severity = TestCaseSeverityLevel.NORMAL,
            failfast = false,
            assertionMode = AssertionMode.Error,
            assertSoftly = false,
            coroutineDebugProbes = false,
            coroutineTestScope = false,
            blockingTest = false,
            retries = null,
            retryDelay = null,
         ),
         factoryId = null,
         parent = null,
      )

      val nested = NestedTest(
         name = TestNameBuilder.builder("prefixes are swallowed").build(),
         test = { },
         xmethod = TestXMethod.NONE,
         config = null,
         type = TestType.Container,
         source = SourceRef.None,
      )
      Materializer().materialize(nested, parent).name.name shouldBe "prefixes are swallowed"
   }

   test("nested xmethod should be forwarded to the materialized TestCase") {

      val parent = TestCase(
         descriptor = Descriptor.TestDescriptor(
            parent = MaterializerTest::class.toDescriptor(),
            id = DescriptorId(value = "parent")
         ),
         name = TestNameBuilder.builder("parent").build(),
         spec = self,
         test = {},
         source = SourceRef.None,
         type = TestType.Container,
         config = null,
         factoryId = null,
         parent = null,
      )

      listOf(TestXMethod.NONE, TestXMethod.FOCUSED, TestXMethod.DISABLED).forEach { xmethod ->
         val nested = NestedTest(
            name = TestNameBuilder.builder("nested").build(),
            test = { },
            xmethod = xmethod,
            config = null,
            type = TestType.Test,
            source = SourceRef.None,
         )
         Materializer().materialize(nested, parent).xmethod shouldBe xmethod
      }
   }

   test("nested factoryId takes precedence over parent factoryId and falls back to parent when null") {
      val parentFactoryId = FactoryId.next()
      val nestedFactoryId = FactoryId.next()

      val parent = TestCase(
         descriptor = Descriptor.TestDescriptor(
            parent = MaterializerTest::class.toDescriptor(),
            id = DescriptorId(value = "parent")
         ),
         name = TestNameBuilder.builder("parent").build(),
         spec = self,
         test = {},
         source = SourceRef.None,
         type = TestType.Container,
         config = null,
         factoryId = parentFactoryId,
         parent = null,
      )

      val withOwnFactoryId = NestedTest(
         name = TestNameBuilder.builder("from-factory").build(),
         test = { },
         xmethod = TestXMethod.NONE,
         config = null,
         type = TestType.Test,
         source = SourceRef.None,
         factoryId = nestedFactoryId,
      )
      Materializer().materialize(withOwnFactoryId, parent).factoryId shouldBe nestedFactoryId

      val inheritingParent = NestedTest(
         name = TestNameBuilder.builder("regular-child").build(),
         test = { },
         xmethod = TestXMethod.NONE,
         config = null,
         type = TestType.Test,
         source = SourceRef.None,
         factoryId = null,
      )
      Materializer().materialize(inheritingParent, parent).factoryId shouldBe parentFactoryId
   }

})
