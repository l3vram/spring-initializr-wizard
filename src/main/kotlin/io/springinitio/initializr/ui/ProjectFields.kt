package io.springinitio.initializr.ui

internal object ProjectFields {
    private val ID_PATTERN = Regex("[a-zA-Z0-9._-]+")
    const val ID_PATTERN_TEXT = "[a-zA-Z0-9._-]+"

    private val JAVA_SEGMENT_PATTERN = Regex("[a-zA-Z_$][a-zA-Z0-9_$]*")

    private val JAVA_KEYWORDS: Set<String> = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
        "class", "const", "continue", "default", "do", "double", "else", "enum",
        "extends", "final", "finally", "float", "for", "goto", "if", "implements",
        "import", "instanceof", "int", "interface", "long", "native", "new",
        "package", "private", "protected", "public", "return", "short", "static",
        "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
        "transient", "try", "void", "volatile", "while",
        "true", "false", "null"
    )

    fun isValidGroupId(value: String): Boolean = ID_PATTERN.matches(value.trim())
    fun isValidArtifactId(value: String): Boolean = ID_PATTERN.matches(value.trim())
    fun isValidName(value: String): Boolean = value.trim().isNotBlank()

    fun isValidPackageName(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return false
        val segments = trimmed.split(".")
        if (segments.any { it.isEmpty() }) return false
        return segments.all { segment ->
            JAVA_SEGMENT_PATTERN.matches(segment) && segment !in JAVA_KEYWORDS
        }
    }

    fun isValidDescription(value: String): Boolean = value.trim().isNotBlank()
    fun isValidBootVersion(value: String): Boolean = value.isNotBlank()

    fun sanitizePackageName(value: String): String {
        val lowered = value.lowercase().map { c ->
            if ((c in 'a'..'z') || (c in '0'..'9') || c == '_' || c == '.') c else '_'
        }.joinToString("")

        val collapsed = Regex("\\.{2,}").replace(lowered, ".")
        val stripped = collapsed.trim('.')
        if (stripped.isEmpty()) return ""

        val segments = stripped.split(".")
            .filter { it.isNotEmpty() }
            .map { segment ->
                if (segment.first().isDigit() || segment in JAVA_KEYWORDS) {
                    "_$segment"
                } else {
                    segment
                }
            }

        return segments.joinToString(".")
    }
}
