package io.github.ajeshab.dotspec

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

object DotSpecJson {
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
        data class Ok(val spec: DotSpec) : ParseResult
        data class Error(val message: String) : ParseResult
    }

    fun parse(text: String): ParseResult = try {
        ParseResult.Ok(json.decodeFromString(DotSpec.serializer(), text))
    } catch (e: SerializationException) {
        ParseResult.Error(e.message?.lineSequence()?.firstOrNull() ?: "Invalid DotSpec JSON")
    } catch (e: IllegalArgumentException) {
        ParseResult.Error(e.message ?: "Invalid DotSpec JSON")
    }

    fun encode(spec: DotSpec, pretty: Boolean = false): String =
        (if (pretty) this.pretty else json).encodeToString(DotSpec.serializer(), spec)
}
