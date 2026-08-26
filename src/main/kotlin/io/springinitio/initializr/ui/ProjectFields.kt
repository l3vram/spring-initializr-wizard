package io.springinitio.initializr.ui

internal object ProjectFields {
    private val ID_PATTERN = Regex("[a-zA-Z0-9._-]+")

    fun isValidGroupId(value: String): Boolean = ID_PATTERN.matches(value.trim())
    fun isValidArtifactId(value: String): Boolean = ID_PATTERN.matches(value.trim())
    fun isValidName(value: String): Boolean = value.trim().isNotBlank()
    fun isValidPackageName(value: String): Boolean = ID_PATTERN.matches(value.trim())
    fun isValidDescription(value: String): Boolean = value.trim().isNotBlank()
    fun isValidBootVersion(value: String): Boolean = value.isNotBlank()
}
