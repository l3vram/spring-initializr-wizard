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
    fun `package name accepted`() {
        assertTrue(ProjectFields.isValidPackageName("com.example.demo"))
        assertTrue(ProjectFields.isValidPackageName("com.example.my_app"))
        assertTrue(ProjectFields.isValidPackageName("a"))
        assertTrue(ProjectFields.isValidPackageName("com.example.demo2"))
    }

    @Test
    fun `package name rejected`() {
        assertFalse(ProjectFields.isValidPackageName(""))
        assertFalse(ProjectFields.isValidPackageName("   "))
        assertFalse(ProjectFields.isValidPackageName("my-app"))
        assertFalse(ProjectFields.isValidPackageName("com..example"))
        assertFalse(ProjectFields.isValidPackageName(".com.example"))
        assertFalse(ProjectFields.isValidPackageName("com.example."))
        assertFalse(ProjectFields.isValidPackageName("com.1example"))
        assertFalse(ProjectFields.isValidPackageName("com.class.demo"))
        assertFalse(ProjectFields.isValidPackageName("com.example.demo!"))
    }

    @Test
    fun `package name sanitized`() {
        assertTrue(ProjectFields.sanitizePackageName("com.example.my-app") == "com.example.my_app")
        assertTrue(ProjectFields.sanitizePackageName("com.example.2fast") == "com.example._2fast")
        assertTrue(ProjectFields.sanitizePackageName("com..example.") == "com.example")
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
