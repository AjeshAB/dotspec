package io.github.ajeshab.dotwidget.js

import io.github.ajeshab.dotwidget.WidgetSize
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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
    /** True when it declares api: a request the runtime makes on every refresh, before load(). */
    val hasApi: Boolean = false,
    /** What its api asks for, when it has one. */
    val api: ApiInfo? = null,
    val hasTimeline: Boolean = false,
    val initialState: JsonElement = JsonObject(emptyMap()),
    val warnings: List<ScriptWarning> = emptyList(),
) {
    fun supports(size: WidgetSize) = size in sizes
    fun uses(capability: String) = capability in uses

    /** Params that hold a key or token: keep their values on the phone, never publish or send them. */
    val secretParams: List<ParamSpec> get() = params.filter { it.secret }

    /**
     * Every host load() may fetch from with these param values: [hosts] plus the host of each
     * Param.url's value (or its default). The runtime checks the same list.
     */
    fun allowedHosts(values: JsonObject): List<String> = (hosts + params.filter { it.format == ParamSpec.FORMAT_URL }.mapNotNull { p ->
        val v = (values[p.key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: (p.default as? JsonPrimitive)?.content
        v?.let(::urlHost)
    }).distinct()
}

/** What a widget's api asks for, from widget({ api: ... }). */
@Serializable
data class ApiInfo(
    /** GET or POST. */
    val method: String = "GET",
    /** The address's host when it is written out in the widget. */
    val host: String? = null,
    /** The Param.url the address starts with, when the person sets the address. */
    val urlParam: String? = null,
    /** The names api.pick keeps from the response. */
    val picks: List<String> = emptyList(),
    /** True when api is a function of ctx, so its address is known only when it runs. */
    val dynamic: Boolean = false,
)

/**
 * The lower-case host of an https address with a domain name, or null: no IP addresses, no local
 * names, port 443 only. The same rule as the runtime's urlHost.
 */
fun urlHost(url: String): String? {
    val m = URL_HOST.find(url) ?: return null
    val h = m.groupValues[1].lowercase()
    val last = h.substringAfterLast('.')
    if (last.none { it in 'a'..'z' } || LOCAL_HOST.containsMatchIn(h) || h.length > 80) return null
    return h
}

private val URL_HOST = Regex("""^https://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+)(:443)?([/?#]|$)""")
private val LOCAL_HOST = Regex("""(^|\.)(localhost|local|internal|lan|home\.arpa)$""")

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
    /** Param.secret: a key or token. Hosts keep it on the phone; it is never published, shared or sent to an AI. */
    val secret: Boolean = false,
    /** "url" for Param.url: an https address whose host load() may fetch from. */
    val format: String? = null,
) {
    companion object {
        const val FORMAT_URL = "url"
    }
}

@Serializable
data class ParamOption(val value: String, val label: String)

/** Something the runtime fixed or ignored, with where it was. Never fatal. */
@Serializable
data class ScriptWarning(val path: String, val message: String)
