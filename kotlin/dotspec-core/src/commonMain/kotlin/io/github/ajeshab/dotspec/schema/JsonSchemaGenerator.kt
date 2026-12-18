package io.github.ajeshab.dotspec.schema

import io.github.ajeshab.dotspec.Doc
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.Limits
import io.github.ajeshab.dotspec.MaxItems
import io.github.ajeshab.dotspec.MaxLen
import io.github.ajeshab.dotspec.Pattern
import io.github.ajeshab.dotspec.Range
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Builds a JSON Schema (draft 2020-12) for DotSpec by walking the kotlinx.serialization
 * descriptors, so the schema is generated from the Kotlin types rather than written by hand.
 * Constraints come from the @Range/@Pattern/@MaxLen/@MaxItems/@Doc annotations on the model.
 */
object JsonSchemaGenerator {
    private const val DEFAULT_DISCRIMINATOR = "type"

    /** The schema of the newest version. Earlier versions keep their frozen files in schema/. */
    fun dotSpecSchema(): JsonObject = generate(DotSpec.serializer().descriptor, "https://raw.githubusercontent.com/AjeshAB/dotspec/main/schema/dotspec.v${Limits.VERSION}.schema.json")

    fun generate(root: SerialDescriptor, id: String): JsonObject {
        val defs = linkedMapOf<String, JsonElement>()
        val rootSchema = schemaFor(root, emptyList(), defs, topLevel = true)
        return buildJsonObject {
            put("\$schema", "https://json-schema.org/draft/2020-12/schema")
            put("\$id", id)
            put("title", "DotSpec v${Limits.VERSION}")
            (rootSchema as JsonObject).forEach { (k, v) -> put(k, v) }
            putJsonObject("\$defs") { defs.forEach { (k, v) -> put(k, v) } }
        }
    }

    private fun defName(d: SerialDescriptor) = d.serialName.removeSuffix("?").substringAfterLast('.')

    private fun schemaFor(
        d: SerialDescriptor,
        annotations: List<Annotation>,
        defs: MutableMap<String, JsonElement>,
        topLevel: Boolean = false,
    ): JsonElement {
        val base: JsonObject = when (val kind = d.kind) {
            is PrimitiveKind -> primitive(kind)
            SerialKind.ENUM -> buildJsonObject {
                put("type", "string")
                putJsonArray("enum") { (0 until d.elementsCount).forEach { add(JsonPrimitive(d.getElementName(it))) } }
            }
            StructureKind.LIST -> buildJsonObject {
                put("type", "array")
                put("items", schemaFor(d.getElementDescriptor(0), emptyList(), defs))
            }
            StructureKind.MAP -> buildJsonObject {
                put("type", "object")
                put("additionalProperties", schemaFor(d.getElementDescriptor(1), emptyList(), defs))
            }
            StructureKind.CLASS, StructureKind.OBJECT -> {
                if (topLevel) objectSchema(d, defs, null) else ref(d, defs) { objectSchema(d, defs, null) }
            }
            PolymorphicKind.SEALED -> ref(d, defs) { sealedSchema(d, defs) }
            else -> error("Unsupported descriptor kind $kind for ${d.serialName}")
        }
        return applyAnnotations(base, annotations)
    }

    private inline fun ref(d: SerialDescriptor, defs: MutableMap<String, JsonElement>, build: () -> JsonObject): JsonObject {
        val name = defName(d)
        if (name !in defs) {
            defs[name] = JsonObject(emptyMap()) // placeholder breaks recursion
            defs[name] = build()
        }
        return buildJsonObject { put("\$ref", "#/\$defs/$name") }
    }

    private fun primitive(kind: PrimitiveKind) = buildJsonObject {
        put(
            "type",
            when (kind) {
                PrimitiveKind.BOOLEAN -> "boolean"
                PrimitiveKind.BYTE, PrimitiveKind.SHORT, PrimitiveKind.INT, PrimitiveKind.LONG -> "integer"
                PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> "number"
                PrimitiveKind.CHAR, PrimitiveKind.STRING -> "string"
            },
        )
    }

    private fun objectSchema(d: SerialDescriptor, defs: MutableMap<String, JsonElement>, discriminator: Pair<String, String>?): JsonObject {
        val required = mutableListOf<String>()
        return buildJsonObject {
            put("type", "object")
            d.annotations.filterIsInstance<Doc>().firstOrNull()?.let { put("description", it.text) }
            putJsonObject("properties") {
                discriminator?.let { (key, value) ->
                    putJsonObject(key) { put("const", value) }
                    required += key
                }
                for (i in 0 until d.elementsCount) {
                    val name = d.getElementName(i)
                    put(name, schemaFor(d.getElementDescriptor(i), d.getElementAnnotations(i), defs))
                    if (!d.isElementOptional(i)) required += name
                }
            }
            putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
            put("additionalProperties", false)
        }
    }

    private fun sealedSchema(d: SerialDescriptor, defs: MutableMap<String, JsonElement>): JsonObject {
        val discriminator = d.annotations.filterIsInstance<JsonClassDiscriminator>().firstOrNull()?.discriminator
            ?: DEFAULT_DISCRIMINATOR
        val subclasses = d.getElementDescriptor(1).elementDescriptors.toList()
        return buildJsonObject {
            put(
                "oneOf",
                JsonArray(
                    subclasses.map { sub ->
                        val name = "${defName(d)}_${defName(sub)}"
                        if (name !in defs) {
                            defs[name] = JsonObject(emptyMap())
                            defs[name] = objectSchema(sub, defs, discriminator to sub.serialName)
                        }
                        buildJsonObject { put("\$ref", "#/\$defs/$name") }
                    },
                ),
            )
        }
    }

    private fun applyAnnotations(base: JsonElement, annotations: List<Annotation>): JsonElement {
        if (annotations.isEmpty() || base !is JsonObject) return base
        val extra = buildJsonObject {
            annotations.forEach { a ->
                when (a) {
                    is Range -> { put("minimum", a.min); put("maximum", a.max) }
                    is Pattern -> put("pattern", a.regex)
                    is MaxLen -> put("maxLength", a.max)
                    is MaxItems -> if (base["type"] == JsonPrimitive("object")) put("maxProperties", a.max) else put("maxItems", a.max)
                    is Doc -> put("description", a.text)
                }
            }
        }
        if (extra.isEmpty()) return base
        // A $ref cannot carry siblings in every validator, so wrap it.
        return if ("\$ref" in base) buildJsonObject {
            putJsonArray("allOf") { add(base) }
            extra.forEach { (k, v) -> put(k, v) }
        } else JsonObject(base + extra)
    }
}
