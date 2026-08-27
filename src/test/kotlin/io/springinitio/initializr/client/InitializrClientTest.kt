package io.springinitio.initializr.client

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

class InitializrClientTest {

    private fun loadFixture(name: String): String =
        InitializrClientTest::class.java.getResourceAsStream("/fixtures/$name")!!
            .bufferedReader(StandardCharsets.UTF_8)
            .use { it.readText() }

    @Test
    fun `parse metadata happy path`() {
        val json = loadFixture("metadata-client.json")
        val client = InitializrClient()
        val meta = client.parseMetadata(json)

        assertNotNull(meta.bootVersion)
        assertTrue(meta.bootVersion!!.values.isNotEmpty())
        assertNotNull(meta.bootVersion!!.default)
        assertNotNull(meta.javaVersion?.default)
        assertNotNull(meta.packaging?.default)

        val groupNames = meta.dependencies?.values?.map { it.name } ?: emptyList()
        assertTrue(groupNames.any { it.contains("Developer Tools") }, "expected a Developer Tools group, got $groupNames")

        assertTrue(meta.dependencies!!.values.flatMap { it.values }.any { it.id == "web" })
    }

    @Test
    fun `form encoding handles multiple deps and spaces`() {
        val captured = StringBuilder()
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/starter.zip") { exchange ->
            captured.append(String(exchange.requestBody.readBytes(), StandardCharsets.UTF_8))
            val body = byteArrayOf()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
            exchange.responseBody.close()
        }
        server.start()
        try {
            val port = server.address.port
            val client = InitializrClient(baseUrl = "http://localhost:$port")
            val request = GenerationRequest(
                bootVersion = "4.1.1.RELEASE",
                javaVersion = "17",
                groupId = "com.example",
                artifactId = "demo",
                version = "0.0.1-SNAPSHOT",
                name = "demo",
                description = "Demo project for Spring Boot",
                packageName = "com.example.demo",
                dependencies = listOf("web", "data-jpa")
            )
            client.generate(request)
            val body = captured.toString()
            assertTrue(body.contains("dependencies=web%2Cdata-jpa") || body.contains("dependencies=web,data-jpa"),
                "dependencies should be joined with comma, got $body")
            assertTrue(body.contains("description=Demo+project+for+Spring+Boot") ||
                body.contains("description=Demo%20project%20for%20Spring%20Boot"),
                "spaces should be encoded, got $body")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `starter zip round-trips with pom xml entry`() {
        val bytes = InitializrClientTest::class.java.getResourceAsStream("/fixtures/starter.zip")!!.use { it.readBytes() }
        val entries = mutableListOf<String>()
        ZipInputStream(bytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.contains("pom.xml"), "expected pom.xml in zip entries, got $entries")
    }

    @Test
    fun `error mapping extracts message from body`() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/starter.zip") { exchange ->
            val body = "{\"message\":\"boom\"}".toByteArray(StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(500, body.size.toLong())
            exchange.responseBody.write(body)
            exchange.responseBody.close()
        }
        server.start()
        try {
            val port = server.address.port
            val client = InitializrClient(baseUrl = "http://localhost:$port")
            val request = GenerationRequest(
                bootVersion = "4.1.1.RELEASE",
                javaVersion = "17",
                groupId = "com.example",
                artifactId = "demo",
                version = "0.0.1-SNAPSHOT",
                name = "demo",
                description = "Demo",
                packageName = "com.example.demo",
                dependencies = emptyList()
            )
            val ex = org.junit.jupiter.api.Assertions.assertThrows(InitializrException::class.java) {
                client.generate(request)
            }
            assertEquals("boom", ex.message)
        } finally {
            server.stop(0)
        }
    }
}
