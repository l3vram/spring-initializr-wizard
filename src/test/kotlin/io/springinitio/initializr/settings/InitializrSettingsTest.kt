package io.springinitio.initializr.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class InitializrSettingsTest {

    @Test
    fun `default server url`() {
        val settings = InitializrSettings()
        assertEquals("https://start.spring.io", settings.serverUrl)
    }

    @Test
    fun `trailing slash stripped`() {
        val settings = InitializrSettings()
        settings.serverUrl = "https://my-corp.example.com/"
        assertEquals("https://my-corp.example.com", settings.serverUrl)
    }

    @Test
    fun `blank input falls back to default`() {
        val settings = InitializrSettings()
        settings.serverUrl = "   "
        assertEquals("https://start.spring.io", settings.serverUrl)
    }

    @Test
    fun `surrounding whitespace trimmed`() {
        val settings = InitializrSettings()
        settings.serverUrl = "  https://my-corp.example.com  "
        assertEquals("https://my-corp.example.com", settings.serverUrl)
    }
}
