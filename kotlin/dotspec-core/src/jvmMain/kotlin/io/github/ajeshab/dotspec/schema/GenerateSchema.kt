package io.github.ajeshab.dotspec.schema

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File

/** Entry point for the :dotspec-core:generateJsonSchema Gradle task. */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "schema/dotspec.v3.schema.json")
    out.parentFile?.mkdirs()
    val pretty = Json { prettyPrint = true }
    out.writeText(pretty.encodeToString(JsonObject.serializer(), JsonSchemaGenerator.dotSpecSchema()) + "\n")
    println("Wrote ${out.absolutePath}")
}
