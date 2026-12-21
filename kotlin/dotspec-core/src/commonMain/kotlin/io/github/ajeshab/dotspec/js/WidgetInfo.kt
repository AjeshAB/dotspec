package io.github.ajeshab.dotspec.js

import io.github.ajeshab.dotspec.WidgetSize
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** What a widget says about itself in widget({ ... }), read without drawing it. */
@Serializable
data class WidgetInfo(
    val runtime: Int,
    val name: String,
    val description: String? = null,
    val sizes: List<WidgetSize>,
    /** What the user can change in the editor, in order. */
    val params: List<ParamSpec> = emptyList(),
    /** Phone data it reads: battery, storage, memory, network, power, audio, alarm, dnd, device, weather, quote, location. */
    val uses: List<String> = emptyList(),
    /** The only hosts its load() may fetch from, over https. */
    val hosts: List<String> = emptyList(),
    /** Minutes between load() runs; 0 when it has no load. */
    val refresh: Int = 0,
    /** Milliseconds between tick actions while it is open in an app; 0 for none. */
    val tick: Int = 0,
    val actions: List<String> = emptyList(),
    val hasLoad: Boolean = false,
    val hasTimeline: Boolean = false,
    val initialState: JsonElement = JsonObject(emptyMap()),
    val warnings: List<ScriptWarning> = emptyList(),
) {
    fun supports(size: WidgetSize) = size in sizes
    fun uses(capability: String) = capability in uses
}

@Serializable
enum class ParamType {
    @SerialName("text") TEXT,
    @SerialName("color") COLOR,
    @SerialName("toggle") TOGGLE,
    @SerialName("number") NUMBER,
    @SerialName("choice") CHOICE,
    @SerialName("date") DATE,
    @SerialName("zone") ZONE,
    @SerialName("icon") ICON,
}

/** One editable setting, from Param.text(...), Param.color(...) and so on. */
@Serializable
data class ParamSpec(
    val key: String,
    val type: ParamType,
    val label: String,
    val default: JsonElement,
    val help: String? = null,
    /** text: the longest value. number: the largest. */
    val max: Double? = null,
    val min: Double? = null,
    val step: Double? = null,
    val options: List<ParamOption> = emptyList(),
)

@Serializable
data class ParamOption(val value: String, val label: String)

/** Something the runtime fixed or ignored, with where it was. Never fatal. */
@Serializable
data class ScriptWarning(val path: String, val message: String)
