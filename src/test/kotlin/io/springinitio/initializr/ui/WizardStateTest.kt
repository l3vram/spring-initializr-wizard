package io.springinitio.initializr.ui

import io.springinitio.initializr.client.InitializrMetadata
import io.springinitio.initializr.client.TextDefault
import io.springinitio.initializr.client.ValueHintBlock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WizardStateTest {

    @Test
    fun `toGenerationRequest carries every field through`() {
        val state = WizardState().apply {
            type = "gradle-project"
            language = "java"
            bootVersion = "4.1.1.RELEASE"
            packaging = "jar"
            javaVersion = "21"
            groupId = "com.example"
            artifactId = "demo"
            version = "1.2.3"
            name = "Demo App"
            description = "A demo project"
            packageName = "com.example.demo"
            selectedDependencies.add("web")
            selectedDependencies.add("data-jpa")
        }

        val form = state.toGenerationRequest().toForm()

        assertEquals("com.example", form["groupId"])
        assertEquals("demo", form["artifactId"])
        assertEquals("Demo App", form["name"])
        assertEquals("A demo project", form["description"])
        assertEquals("com.example.demo", form["packageName"])
        assertEquals("1.2.3", form["version"])
        assertEquals("web,data-jpa", form["dependencies"])
    }

    @Test
    fun `empty boot version falls back to metadata default`() {
        val state = WizardState().apply {
            metadata = InitializrMetadata(
                bootVersion = ValueHintBlock(default = "3.5.0", values = emptyList()),
                packaging = null,
                javaVersion = null,
                language = null,
                groupId = null,
                artifactId = null,
                version = null,
                name = null,
                description = null,
                packageName = null,
                dependencies = null
            )
            bootVersion = ""
        }

        assertEquals("3.5.0", state.toGenerationRequest().bootVersion)
    }

    @Test
    fun `empty java version falls back to metadata default then 17`() {
        val stateWithMetadataDefault = WizardState().apply {
            metadata = InitializrMetadata(
                bootVersion = null,
                packaging = null,
                javaVersion = ValueHintBlock(default = "21", values = emptyList()),
                language = null,
                groupId = null,
                artifactId = null,
                version = null,
                name = null,
                description = null,
                packageName = null,
                dependencies = null
            )
            javaVersion = ""
        }
        assertEquals("21", stateWithMetadataDefault.toGenerationRequest().javaVersion)

        val stateWithoutMetadata = WizardState().apply {
            javaVersion = ""
        }
        assertEquals("17", stateWithoutMetadata.toGenerationRequest().javaVersion)
    }

    @Test
    fun `empty version falls back to default snapshot`() {
        val state = WizardState().apply {
            version = ""
        }
        assertEquals("0.0.1-SNAPSHOT", state.toGenerationRequest().version)
    }

    @Test
    fun `empty version falls back to metadata default when present`() {
        val state = WizardState().apply {
            metadata = InitializrMetadata(
                bootVersion = null,
                packaging = null,
                javaVersion = null,
                language = null,
                groupId = null,
                artifactId = null,
                version = TextDefault(default = "9.9.9"),
                name = null,
                description = null,
                packageName = null,
                dependencies = null
            )
            version = ""
        }
        assertEquals("9.9.9", state.toGenerationRequest().version)
    }

    @Test
    fun `serverUrl defaults to start spring io`() {
        val state = WizardState()
        assertEquals("https://start.spring.io", state.serverUrl)
    }

    @Test
    fun `toGenerationRequest joins three selected dependencies for the commitModule request`() {
        val state = WizardState().apply {
            groupId = "com.example"
            artifactId = "demo"
            selectedDependencies.add("web")
            selectedDependencies.add("data-jpa")
            selectedDependencies.add("security")
        }

        val form = state.toGenerationRequest().toForm()

        assertEquals("web,data-jpa,security", form["dependencies"])
    }
}
