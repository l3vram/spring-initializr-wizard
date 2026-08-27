package io.springinitio.initializr.client

data class InitializrMetadata(
    val bootVersion: ValueHintBlock?,
    val packaging: ValueHintBlock?,
    val javaVersion: ValueHintBlock?,
    val language: ValueHintBlock?,
    val groupId: TextDefault?,
    val artifactId: TextDefault?,
    val version: TextDefault?,
    val name: TextDefault?,
    val description: TextDefault?,
    val packageName: TextDefault?,
    val dependencies: DependencyGroups?
)

data class ValueHintBlock(val default: String?, val values: List<ValueHint>)
data class ValueHint(val id: String, val name: String?, val description: String?)
data class TextDefault(val default: String?)
data class DependencyGroups(val values: List<DependencyGroup>)
data class DependencyGroup(
    val id: String?,
    val name: String,
    val values: List<DependencyDescriptor>
)
data class DependencyDescriptor(
    val id: String,
    val name: String,
    val description: String?
)

data class GenerationRequest(
    val type: String = "maven-project",
    val language: String = "java",
    val bootVersion: String,
    val packaging: String = "jar",
    val javaVersion: String,
    val groupId: String,
    val artifactId: String,
    val version: String,
    val name: String,
    val description: String,
    val packageName: String,
    val dependencies: List<String>
) {
    fun toForm(): Map<String, String> = mapOf(
        "type" to type,
        "language" to language,
        "bootVersion" to bootVersion,
        "packaging" to packaging,
        "javaVersion" to javaVersion,
        "groupId" to groupId,
        "artifactId" to artifactId,
        "version" to version,
        "name" to name,
        "description" to description,
        "packageName" to packageName,
        "dependencies" to dependencies.joinToString(",")
    )
}
