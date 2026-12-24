package io.github.ajeshab.dotwidget

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

object DotWidgetJson {
    /** Strict: unknown keys are errors, so AI drift or tampering never gets silently ignored. */
    val json: Json = Json {
        ignoreUnknownKeys = false
        explicitNulls = false
        encodeDefaults = false
        classDiscriminator = "type"
        prettyPrint = false
    }

    val pretty: Json = Json(json) { prettyPrint = true }

    sealed interface ParseResult {
        data class Ok(val spec: DotWidgetSpec) : ParseResult
        data class Error(val message: String) : ParseResult
    }

    fun parse(text: String): ParseResult = try {
        ParseResult.Ok(json.decodeFromString(DotWidgetSpec.serializer(), text))
    } catch (e: SerializationException) {
        ParseResult.Error(e.message?.lineSequence()?.firstOrNull() ?: "Invalid DotWidget JSON")
    } catch (e: IllegalArgumentException) {
        ParseResult.Error(e.message ?: "Invalid DotWidget JSON")
    }

    fun encode(spec: DotWidgetSpec, pretty: Boolean = false): String =
        (if (pretty) this.pretty else json).encodeToString(DotWidgetSpec.serializer(), spec)
}
