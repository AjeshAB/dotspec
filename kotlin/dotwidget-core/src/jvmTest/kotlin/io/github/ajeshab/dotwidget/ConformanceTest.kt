package io.github.ajeshab.dotwidget

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** The tree validator against the shared corpus. Samples are JavaScript: see dotwidget-quickjs. */
class ConformanceTest {
    private val dir = File(System.getProperty("dotwidget.conformance"))

    @Test
    fun `each invalid conformance case fails with the expected code`() {
        val cases = Json.parseToJsonElement(File(dir, "invalid.json").readText()) as JsonArray
        assertTrue(cases.size >= 60)
        val failures = cases.mapNotNull { el ->
            val case = el.jsonObject
            val name = case["name"]!!.jsonPrimitive.content
            val expect = case["expect"]!!.jsonPrimitive.content
            val result = DotWidgetValidator.validate(case["spec"].toString())
            when {
                result.isValid -> "$name: expected [$expect] but the spec was valid"
                result.errors.none { it.code == expect } -> "$name: expected [$expect], got ${result.errors}"
                else -> null
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    /** The old JSON samples are kept as inputs for the converter; trees without games still validate. */
    @Test
    fun `old JSON widgets without games or pages still validate as trees`() {
        val files = File(dir, "legacy").listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }
        assertEquals(37, files.size)
        val problems = files.filter { "\"game\"" !in it.readText() && "\"html\"" !in it.readText() }.flatMap { f ->
            DotWidgetValidator.validate(f.readText()).errors.map { "${f.name}: $it" }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }
}
