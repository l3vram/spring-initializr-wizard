package io.springinitio.initializr.client

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

class InitializrClient(
    private val baseUrl: String = "https://start.spring.io",
    private val userAgent: String = "spring-initializr-wizard/0.1.0"
) {
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    private val gson: Gson = GsonBuilder().create()

    fun fetchMetadata(): InitializrMetadata {
        val request = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl/metadata/client"))
            .timeout(Duration.ofSeconds(30))
            .header("User-Agent", userAgent)
            .header("Accept", "application/vnd.initializr.v2.2+json")
            .GET()
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw InitializrException("HTTP ${response.statusCode()}")
        }
        return try {
            gson.fromJson(response.body(), InitializrMetadata::class.java)
        } catch (e: Exception) {
            throw InitializrException("Failed to parse metadata", e)
        }
    }

    fun parseMetadata(json: String): InitializrMetadata =
        try {
            gson.fromJson(json, InitializrMetadata::class.java)
        } catch (e: Exception) {
            throw InitializrException("Failed to parse metadata", e)
        }

    fun generate(request: GenerationRequest): ByteArray {
        val form = request.toForm()
            .entries
            .joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, StandardCharsets.UTF_8)}=${
                URLEncoder.encode(v, StandardCharsets.UTF_8)}"
            }
        val httpRequest = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl/starter.zip"))
            .timeout(Duration.ofSeconds(120))
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build()
        val response = http.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray())
        if (response.statusCode() !in 200..299) {
            val message = extractErrorMessage(response.body())
            throw InitializrException(message ?: "HTTP ${response.statusCode()}")
        }
        return response.body()
    }

    private fun extractErrorMessage(body: ByteArray): String? {
        return try {
            val json = String(body, StandardCharsets.UTF_8)
            val obj = gson.fromJson(json, Map::class.java)
            obj?.get("message") as? String
        } catch (_: Exception) {
            null
        }
    }
}
