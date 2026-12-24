package io.github.ajeshab.dotwidget.js

import kotlinx.serialization.Serializable

/**
 * Turns an old DotWidget JSON widget into a JavaScript widget that draws the same thing, by running
 * js/legacy.js in a fresh engine. Use it once per stored widget when moving to JavaScript.
 */
object LegacyWidgets {
    @Serializable
    data class Converted(val source: String, val notes: List<String> = emptyList())

    suspend fun toJs(engines: JsEngineFactory, specJson: String, name: String): Converted {
        val engine = engines.create(JsLimits())
        try {
            engine.function("__h_input") { specJson }
            engine.function("__h_name") { name }
            engine.eval(RuntimeScripts.legacy, "legacy.js")
            val out = engine.eval("JSON.stringify(__legacy.toJs(__h_input(), { name: __h_name() }))", "call.js")
                ?: throw WidgetScriptException("The converter returned nothing.")
            return WidgetSession.json.decodeFromString(Converted.serializer(), out)
        } catch (e: WidgetScriptException) {
            throw e
        } catch (e: Exception) {
            throw WidgetScriptException(e.message ?: "Could not convert this widget.", e)
        } finally {
            engine.close()
        }
    }
}
