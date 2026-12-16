package com.sksamuel.kotest.matchers.paths

import com.google.common.jimfs.Configuration
import com.google.common.jimfs.Jimfs
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.paths.containFile
import io.kotest.matchers.paths.containFiles
import io.kotest.matchers.paths.shouldBeAFile
import io.kotest.matchers.paths.shouldBeEmptyDirectory
import io.kotest.matchers.paths.shouldBeLarger
import io.kotest.matchers.paths.shouldContainNFiles
import io.kotest.matchers.paths.shouldNotBeEmptyDirectory
import io.kotest.matchers.paths.shouldNotContainNFiles
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.nio.file.DirectoryStream
import java.nio.file.FileSystem
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.Path

class PathMatchersTest : FunSpec({

   test("file containment matchers close the directory stream") {
      val fs = mockk<FileSystem>(relaxed = true)
      val dir = object : Path by Path("dir") {
         override fun getFileSystem(): FileSystem = fs
      }
      for (matcher in listOf(containFile("missing"), containFiles(listOf("missing")))) {
         val stream = mockk<DirectoryStream<Path>>(relaxUnitFun = true)
         every { fs.provider().newDirectoryStream(dir, any()) } returns stream
         every { stream.iterator() } returns mutableListOf<Path>().iterator()

         matcher.test(dir).passed() shouldBe false

         verify(exactly = 1) { stream.close() }
      }
   }

   context("Be a file") {
      test("Should fail for files that don't exist") {
         shouldThrow<AssertionError> { Path("abc").shouldBeAFile() }
      }
   }

   test("directory should be empty (deprecated)") {
      val path = Files.createTempDirectory("testdir")
      path.shouldBeEmptyDirectory()
      Files.write(path.resolve("testfile.txt"), byteArrayOf(1, 2, 3))
      path.shouldNotBeEmptyDirectory()
   }

   test("directory should be empty") {
      val path = Files.createTempDirectory("testdir")
      path.shouldBeEmptyDirectory()
      Files.write(path.resolve("testfile.txt"), byteArrayOf(1, 2, 3))
      path.shouldNotBeEmptyDirectory()
   }

   test("beLarger should compare file sizes") {
      val dir = Files.createTempDirectory("testdir")
      Files.write(dir.resolve("a"), byteArrayOf(1, 2, 3))
      Files.write(dir.resolve("b"), byteArrayOf(1, 2))
      dir.resolve("a").shouldBeLarger(dir.resolve("b"))
      shouldThrow<AssertionError> {
         dir.resolve("b").shouldBeLarger(dir.resolve("a"))
      }.message shouldBe "Path ${dir.resolve("b")} (2 bytes) should be larger than ${dir.resolve("a")} (3 bytes)"
   }

   context("containNFiles with non-standard filesystem") {
      test("should work with Jimfs in-memory filesystem") {
         val fs = Jimfs.newFileSystem(Configuration.unix())
         val dir = fs.getPath("/testdir")
         Files.createDirectory(dir)

         // Initially empty directory should contain 0 files
         dir.shouldContainNFiles(0)
         dir.shouldNotContainNFiles(1)

         // Add one file
         Files.createFile(dir.resolve("file1.txt"))
         dir.shouldContainNFiles(1)
         dir.shouldNotContainNFiles(0)
         dir.shouldNotContainNFiles(2)

         // Add two more files
         Files.createFile(dir.resolve("file2.txt"))
         Files.createFile(dir.resolve("file3.txt"))
         dir.shouldContainNFiles(3)
         dir.shouldNotContainNFiles(2)

         // Test that it fails for wrong count
         shouldThrow<AssertionError> {
            dir.shouldContainNFiles(5)
         }

         fs.close()
      }

      test("should count files and directories separately with Jimfs") {
         val fs = Jimfs.newFileSystem(Configuration.unix())
         val dir = fs.getPath("/testdir")
         Files.createDirectory(dir)

         // Add files and subdirectories
         Files.createFile(dir.resolve("file1.txt"))
         Files.createFile(dir.resolve("file2.txt"))
         Files.createDirectory(dir.resolve("subdir1"))
         Files.createDirectory(dir.resolve("subdir2"))

         // Should count both files and directories
         dir.shouldContainNFiles(4)

         fs.close()
      }

      test("should fail gracefully for a non-directory (isDir = false) instead of throwing") {
         val fs = Jimfs.newFileSystem(Configuration.unix())

         // a regular file is not a directory
         val file = fs.getPath("/file.txt")
         Files.createFile(file)
         // a non-directory does not contain N files, so shouldNotContainNFiles passes
         // (before the fix this threw NotDirectoryException from newDirectoryStream)
         file.shouldNotContainNFiles(0)
         file.shouldNotContainNFiles(3)
         // shouldContainNFiles produces a clean failed assertion, not a thrown IOException
         shouldThrow<AssertionError> { file.shouldContainNFiles(0) }

         // a path that does not exist is likewise not a directory
         val missing = fs.getPath("/does-not-exist")
         missing.shouldNotContainNFiles(0)
         shouldThrow<AssertionError> { missing.shouldContainNFiles(1) }

         fs.close()
      }
   }
})
