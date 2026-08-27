package io.springinitio.initializr.ui

import io.springinitio.initializr.client.DependencyGroup
import io.springinitio.initializr.client.GenerationRequest
import io.springinitio.initializr.client.InitializrMetadata

class WizardState {
    var metadata: InitializrMetadata? = null
    var groups: List<DependencyGroup> = emptyList()
    val selectedDependencies = LinkedHashSet<String>()

    // Settings fields
    var type: String = "maven-project"
    var language: String = "java"
    var bootVersion: String = ""
    var packaging: String = "jar"
    var javaVersion: String = "17"
    var groupId: String = ""
    var artifactId: String = ""
    var version: String = "0.0.1-SNAPSHOT"
    var name: String = ""
    var description: String = ""
    var packageName: String = ""
    var serverUrl: String = "https://start.spring.io"

    fun toGenerationRequest(): GenerationRequest = GenerationRequest(
        type = type,
        language = language,
        bootVersion = bootVersion.ifEmpty { metadata?.bootVersion?.default ?: "" },
        packaging = packaging,
        javaVersion = javaVersion.ifEmpty { metadata?.javaVersion?.default ?: "17" },
        groupId = groupId,
        artifactId = artifactId,
        version = version.ifBlank { metadata?.version?.default ?: "0.0.1-SNAPSHOT" },
        name = name,
        description = description,
        packageName = packageName,
        dependencies = selectedDependencies.toList()
    )
}
