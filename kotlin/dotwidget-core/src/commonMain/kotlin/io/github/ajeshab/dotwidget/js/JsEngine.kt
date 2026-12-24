package io.github.ajeshab.dotwidget.js

/**
 * One JavaScript engine, used for one session and then closed, so nothing stays in memory
 * between runs. Only strings cross between the engine and Kotlin.
 *
 * Implementations: `QuickJsEngine` in the dotwidget-quickjs module (Android, JVM, iOS). Swift hosts
 * use JavaScriptCore through DotWidgetKit instead.
 */
interface JsEngine : AutoCloseable {
    /** Runs [code] as a script and returns its completion value as a string (null if it isn't one). */
    suspend fun eval(code: String, file: String = "script.js"): String?

    /**
     * Compiles [code] to engine bytecode for [evalCompiled], or returns null when the engine
     * can't. Hosts cache the bytes so a widget is parsed once, not on every run.
     */
    fun compile(code: String, file: String = "script.js"): ByteArray? = null

    /** Runs bytecode made by [compile] in this engine (same engine version). */
    suspend fun evalCompiled(bytecode: ByteArray): String? = error("This engine has no bytecode")

    /** Defines a global function [name] that takes and returns strings. */
    fun function(name: String, fn: (List<String?>) -> String?)

    /** Defines a global async function [name]: in JavaScript it returns a Promise of the string. */
    fun asyncFunction(name: String, fn: suspend (List<String?>) -> String?)

    /** A version that changes whenever bytecode from older versions can't be used. */
    val bytecodeVersion: String get() = "none"
}

/** Hard limits for one engine. A widget that goes past them fails that run, nothing else. */
data class JsLimits(
    val memoryBytes: Long = 16L * 1024 * 1024,
    val stackBytes: Long = 512L * 1024,
    /** Time JavaScript may run in one call (render, action, timeline). */
    val callTimeoutMs: Long = 2_000,
    /** Time load() may take, waiting on fetch included. */
    val loadTimeoutMs: Long = 15_000,
)

fun interface JsEngineFactory {
    fun create(limits: JsLimits): JsEngine
}

/** A JavaScript error, a time-out or a widget that broke a limit. */
class WidgetScriptException(message: String, cause: Throwable? = null) : Exception(message, cause)
