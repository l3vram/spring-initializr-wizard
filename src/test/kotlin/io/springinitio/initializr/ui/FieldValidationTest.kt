package io.springinitio.initializr.ui

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FieldValidationTest {

    @Test
    fun `valid group id accepted`() {
        assertTrue(ProjectFields.isValidGroupId("com.example"))
        assertTrue(ProjectFields.isValidGroupId("com.example.demo"))
        assertTrue(ProjectFields.isValidGroupId("org.springframework-boot"))
    }

    @Test
    fun `invalid group id rejected`() {
        assertFalse(ProjectFields.isValidGroupId(""))
        assertFalse(ProjectFields.isValidGroupId("  "))
        assertFalse(ProjectFields.isValidGroupId("com example"))
        assertFalse(ProjectFields.isValidGroupId("com.example.demo中文"))
        assertFalse(ProjectFields.isValidGroupId("com.example@demo"))
    }

    @Test
    fun `valid artifact id accepted`() {
        assertTrue(ProjectFields.isValidArtifactId("demo"))
        assertTrue(ProjectFields.isValidArtifactId("my-app"))
        assertTrue(ProjectFields.isValidArtifactId("my_app"))
    }

    @Test
    fun `invalid artifact id rejected`() {
        assertFalse(ProjectFields.isValidArtifactId(""))
        assertFalse(ProjectFields.isValidArtifactId("my app"))
        assertFalse(ProjectFields.isValidArtifactId("my/app"))
        assertFalse(ProjectFields.isValidArtifactId("app#1"))
    }

    @Test
    fun `name must be non blank`() {
        assertTrue(ProjectFields.isValidName("My Project"))
        assertFalse(ProjectFields.isValidName(""))
        assertFalse(ProjectFields.isValidName("   "))
    }

    @Test
    fun `package name follows id pattern`() {
        assertTrue(ProjectFields.isValidPackageName("com.example.demo"))
        assertFalse(ProjectFields.isValidPackageName("com.example.demo!"))
    }

    @Test
    fun `description must be non blank`() {
        assertTrue(ProjectFields.isValidDescription("A demo project"))
        assertFalse(ProjectFields.isValidDescription(""))
        assertFalse(ProjectFields.isValidDescription("   \t  "))
    }

    @Test
    fun `boot version must be selected`() {
        assertTrue(ProjectFields.isValidBootVersion("3.3.0"))
        assertFalse(ProjectFields.isValidBootVersion(""))
    }
}
