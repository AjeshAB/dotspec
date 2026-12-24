package io.github.ajeshab.dotwidget

import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.fail
import kotlin.time.Instant

/** conformance/resolve.json: every renderer must print exactly these values. */
class ResolveConformanceTest {
    private val file = File(System.getProperty("dotwidget.conformance"), "resolve.json")

    @Test
    fun `binding resolution matches the conformance file`() {
        val cases = Json.parseToJsonElement(file.readText()).jsonObject["cases"]!!.jsonArray
        val failures = mutableListOf<String>()
        for (el in cases) {
            val case = el.jsonObject
            val name = case["name"]!!.jsonPrimitive.content
            val resolver = BindingResolver(spec(case["data"]!!.jsonObject), device(case["device"]!!.jsonObject))
            case["text"]?.jsonObject?.forEach { (template, want) ->
                val got = resolver.text(template)
                if (got != want.jsonPrimitive.content) failures += "$name: text $template -> \"$got\", want \"${want.jsonPrimitive.content}\""
            }
            case["fraction"]?.jsonObject?.forEach { (value, want) ->
                val got = resolver.fraction(value).toDouble()
                if (abs(got - want.jsonPrimitive.double) > 0.001) failures += "$name: fraction $value -> $got, want ${want.jsonPrimitive.double}"
            }
            case["icon"]?.jsonObject?.forEach { (value, want) ->
                val got = resolver.icon(value)
                if (got != want.jsonPrimitive.content) failures += "$name: icon $value -> $got, want ${want.jsonPrimitive.content}"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    private fun spec(data: JsonObject): DotWidgetSpec {
        val json = """{"v":1,"size":"medium","data":$data,"root":{"type":"text","value":"x"}}"""
        return (DotWidgetJson.parse(json) as DotWidgetJson.ParseResult.Ok).spec
    }

    private fun device(d: JsonObject): DeviceSnapshot {
        val w = d["weather"]?.jsonObject
        val q = d["quote"]?.jsonObject
        return DeviceSnapshot(
            now = Instant.parse(d["now"]!!.jsonPrimitive.content),
            zone = TimeZone.of(d["zone"]!!.jsonPrimitive.content),
            batteryLevel = d["batteryLevel"]?.jsonPrimitive?.int,
            charging = d["charging"]?.jsonPrimitive?.booleanOrNull ?: false,
            weather = w?.let {
                WeatherSnapshot(
                    it["tempC"]!!.jsonPrimitive.int, it["highC"]!!.jsonPrimitive.int, it["lowC"]!!.jsonPrimitive.int,
                    it["condition"]!!.jsonPrimitive.content, it["icon"]!!.jsonPrimitive.content, it["place"]!!.jsonPrimitive.content,
                )
            },
            quote = q?.let { QuoteSnapshot(it["text"]!!.jsonPrimitive.content, it["author"]!!.jsonPrimitive.content) },
        )
    }
}
