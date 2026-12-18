package io.github.ajeshab.dotspec

import io.github.ajeshab.dotspec.schema.JsonSchemaGenerator
import com.fasterxml.jackson.databind.ObjectMapper
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class SamplesAndConformanceTest {
    private val samplesDir = File(System.getProperty("dotspec.samples"))
    private val conformance = File(System.getProperty("dotspec.conformance"), "invalid.json")
    private val samples = samplesDir.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }

    private val schema = run {
        val text = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), JsonSchemaGenerator.dotSpecSchema())
        JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(text)
    }
    private val mapper = ObjectMapper()

    @Test
    fun `there are 31 samples`() {
        assertEquals(31, samples.size, samples.joinToString { it.name })
    }

    @Test
    fun `v1 samples still pass the frozen v1 schema`() {
        val v1 = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
            .getSchema(File(System.getProperty("dotspec.schema.v1")).readText())
        val v1Samples = samples.filter { mapper.readTree(it)["v"].asInt() == 1 }
        assertEquals(20, v1Samples.size)
        val problems = v1Samples.flatMap { f -> v1.validate(mapper.readTree(f)).map { "${f.name}: ${it.message}" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `each sample says the lowest version it needs`() {
        samples.forEach { f ->
            val spec = (DotSpecJson.parse(f.readText()) as DotSpecJson.ParseResult.Ok).spec
            assertEquals(Versions.required(spec), spec.v, f.name)
        }
    }

    @Test
    fun `every sample validates with no errors or warnings`() {
        val problems = samples.flatMap { f ->
            DotSpecValidator.validate(f.readText()).issues.map { "${f.name}: $it" }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `every sample passes the generated JSON schema`() {
        val problems = samples.flatMap { f -> schema.validate(mapper.readTree(f)).map { "${f.name}: ${it.message}" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `samples round-trip through the Kotlin model`() {
        samples.forEach { f ->
            val spec = (DotSpecJson.parse(f.readText()) as DotSpecJson.ParseResult.Ok).spec
            val again = (DotSpecJson.parse(DotSpecJson.encode(spec)) as DotSpecJson.ParseResult.Ok).spec
            assertEquals(spec, again, f.name)
        }
    }

    @Test
    fun `size in file name matches the spec`() {
        samples.forEach { f ->
            val spec = (DotSpecJson.parse(f.readText()) as DotSpecJson.ParseResult.Ok).spec
            assertTrue(f.name.contains("-${spec.size.id}-"), f.name)
        }
    }

    @Test
    fun `each invalid conformance case fails with the expected code`() {
        val cases = Json.parseToJsonElement(conformance.readText()) as JsonArray
        assertTrue(cases.size >= 20)
        val failures = cases.mapNotNull { el ->
            val case = el.jsonObject
            val name = case["name"]!!.jsonPrimitive.content
            val expect = case["expect"]!!.jsonPrimitive.content
            val result = DotSpecValidator.validate(case["spec"].toString())
            when {
                result.isValid -> "$name: expected [$expect] but the spec was valid"
                result.errors.none { it.code == expect } -> "$name: expected [$expect], got ${result.errors}"
                else -> null
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test
    fun `checked-in schema file is up to date`() {
        val file = File(System.getProperty("dotspec.schema"))
        assertTrue(file.exists(), "Run ./gradlew :dotspec-core:generateJsonSchema")
        val expected = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), JsonSchemaGenerator.dotSpecSchema()) + "\n"
        assertEquals(expected, file.readText(), "Schema is stale: run ./gradlew :dotspec-core:generateJsonSchema")
    }
}
