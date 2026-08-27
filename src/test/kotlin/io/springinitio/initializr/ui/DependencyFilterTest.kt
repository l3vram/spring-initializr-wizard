package io.springinitio.initializr.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DependencyFilterTest {

    private val items = listOf(
        DepItem("web", "Spring Web", "Build web, including RESTful, applications", "Web"),
        DepItem("webflux", "Spring Reactive Web", "Build reactive web applications", "Web"),
        DepItem("data-jpa", "Spring Data JPA", "Persist data in SQL stores", "SQL"),
        DepItem("actuator", "Spring Boot Actuator", null, "Ops")
    )

    @Test
    fun `blank query returns all items in original order`() {
        val result = filterDependencies(items, "")
        assertEquals(items, result)
    }

    @Test
    fun `whitespace only query returns all items`() {
        val result = filterDependencies(items, "   ")
        assertEquals(items, result)
    }

    @Test
    fun `query matching a name returns only matching items`() {
        val result = filterDependencies(items, "Reactive")
        assertEquals(listOf(items[1]), result)
    }

    @Test
    fun `query matching a description returns item whose name does not match`() {
        val result = filterDependencies(items, "Persist")
        assertEquals(listOf(items[2]), result)
    }

    @Test
    fun `query matching a group name returns every item in that group`() {
        val result = filterDependencies(items, "Web")
        assertEquals(listOf(items[0], items[1]), result)
    }

    @Test
    fun `matching is case-insensitive`() {
        val result = filterDependencies(items, "WEB")
        assertEquals(listOf(items[0], items[1]), result)
    }

    @Test
    fun `multi-term query requires all terms`() {
        val result = filterDependencies(items, "spring reactive")
        assertEquals(listOf(items[1]), result)
    }

    @Test
    fun `item with null description does not throw and matches by name or group`() {
        val result = filterDependencies(items, "Actuator")
        assertEquals(listOf(items[3]), result)

        val byGroup = filterDependencies(items, "Ops")
        assertEquals(listOf(items[3]), byGroup)
    }

    @Test
    fun `query matching nothing returns empty list`() {
        val result = filterDependencies(items, "nonexistent-term-xyz")
        assertTrue(result.isEmpty())
    }

    @Test
    fun `results preserve input order`() {
        val result = filterDependencies(items, "Spring")
        assertEquals(listOf(items[0], items[1], items[2], items[3]), result)
    }
}
