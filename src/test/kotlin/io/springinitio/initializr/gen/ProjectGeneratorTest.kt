package io.springinitio.initializr.gen

import io.springinitio.initializr.client.InitializrClient
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProjectGeneratorTest {

    private fun dummyClient(): InitializrClient = InitializrClient()

    private fun loadFixture(name: String): ByteArray {
        val url = javaClass.classLoader.getResource("fixtures/$name")
            ?: throw IllegalStateException("missing fixture $name")
        return url.openStream().use { it.readBytes() }
    }

    @Test
    fun `happy path extracts pom and source dir`(@TempDir tempDir: Path) {
        val bytes = loadFixture("starter.zip")
        val result = ProjectGenerator(dummyClient()).unzip(bytes, tempDir, null)

        assertTrue(Files.exists(tempDir.resolve("pom.xml")), "pom.xml should exist at root")
        assertTrue(Files.isDirectory(tempDir.resolve("src/main/java")), "src/main/java dir should exist")
        assertTrue(result.skippedEntries.isEmpty(), "no entries should be skipped")
    }

    @Test
    fun `path traversal entries are skipped`(@TempDir tempDir: Path) {
        val malicious = buildMaliciousZip()
        val result = ProjectGenerator(dummyClient()).unzip(malicious, tempDir, null)

        println("SKIPPED=${result.skippedEntries}")
        assertTrue(result.skippedEntries.any { it.endsWith("evil.txt") }, "evil entry should be skipped")
        assertFalse(
            Files.exists(tempDir.resolve("evil.txt")),
            "evil.txt must not exist inside the target dir"
        )
        assertFalse(
            Files.exists(tempDir.parent.resolve("evil.txt")),
            "evil.txt must not escape the target dir"
        )
    }

    private fun buildMaliciousZip(): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        ZipOutputStream(buf).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.txt"))
            zos.write("pwned".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("safe.txt"))
            zos.write("ok".toByteArray())
            zos.closeEntry()
        }
        return buf.toByteArray()
    }
}
