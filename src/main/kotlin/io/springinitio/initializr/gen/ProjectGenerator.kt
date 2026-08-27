package io.springinitio.initializr.gen

import io.springinitio.initializr.client.InitializrClient
import io.springinitio.initializr.client.InitializrException
import java.io.ByteArrayInputStream
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.util.zip.ZipInputStream

class ProjectGenerator(private val client: InitializrClient) {

    data class Result(val targetDir: Path, val skippedEntries: List<String>)

    fun generate(request: io.springinitio.initializr.client.GenerationRequest, targetDir: Path, indicator: com.intellij.openapi.progress.ProgressIndicator? = null): Result {
        val bytes = client.generate(request)
        return unzip(bytes, targetDir, indicator)
    }

    internal fun unzip(bytes: ByteArray, targetDir: Path, indicator: com.intellij.openapi.progress.ProgressIndicator?): Result {
        if (!Files.exists(targetDir)) {
            Files.createDirectories(targetDir)
        }
        val targetReal = targetDir.toRealPath()
        val posix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix")
        val skipped = mutableListOf<String>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                indicator?.checkCanceled()
                val name = entry.name
                indicator?.text = name

                val resolved = targetReal.resolve(name)
                val normalized = resolved.normalize()
                val escapes = name.contains("..") || !normalized.startsWith(targetReal)
                if (escapes) {
                    skipped.add(name)
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                if (entry.isDirectory) {
                    Files.createDirectories(resolved)
                } else {
                    Files.createDirectories(resolved.parent ?: targetReal)
                    Files.copy(zis, resolved, StandardCopyOption.REPLACE_EXISTING)
                    if (posix && isExecutableScript(name)) {
                        Files.setPosixFilePermissions(resolved, PosixFilePermissions.fromString("rwxr-xr-x"))
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return Result(targetReal, skipped)
    }

    private fun isExecutableScript(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith("mvnw") || lower.endsWith("gradlew") || lower.endsWith("mvnw.cmd") || lower.endsWith("gradlew.bat")
    }
}
