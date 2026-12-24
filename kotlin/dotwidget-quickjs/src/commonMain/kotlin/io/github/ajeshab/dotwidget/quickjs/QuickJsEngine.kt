package io.github.ajeshab.dotwidget.quickjs

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import io.github.ajeshab.dotwidget.js.JsEngine
import io.github.ajeshab.dotwidget.js.JsEngineFactory
import io.github.ajeshab.dotwidget.js.JsLimits
import kotlinx.coroutines.Dispatchers

/**
 * [JsEngine] on QuickJS (quickjs-kt): small, starts in a few milliseconds, and enforces a memory
 * limit and a time limit, so a broken widget can't hurt the host. Every session gets its own
 * runtime, closed right after.
 */
class QuickJsEngine(limits: JsLimits) : JsEngine {
    private val js = QuickJs.create(Dispatchers.Default).apply {
        memoryLimit = limits.memoryBytes
        maxStackSize = limits.stackBytes
        evaluationTimeoutMillis = limits.callTimeoutMs
    }

    override suspend fun eval(code: String, file: String): String? = js.evaluate<Any?>(code, file).asText()

    override fun compile(code: String, file: String): ByteArray = js.compile(code, file)

    override suspend fun evalCompiled(bytecode: ByteArray): String? = js.evaluate<Any?>(bytecode).asText()

    override fun function(name: String, fn: (List<String?>) -> String?) {
        js.function(name) { args -> fn(args.map { it?.toString() }) }
    }

    override fun asyncFunction(name: String, fn: suspend (List<String?>) -> String?) {
        js.asyncFunction(name) { args -> fn(args.map { it?.toString() }) }
    }

    override val bytecodeVersion: String get() = "quickjs-${js.version}"

    override fun close() = js.close()

    private fun Any?.asText(): String? = when (this) {
        null, Unit -> null
        is String -> this
        is Double -> if (this % 1.0 == 0.0 && kotlin.math.abs(this) < 1e15) toLong().toString() else toString()
        else -> toString()
    }
}

/** Hand this to WidgetRuntime. */
object QuickJsEngineFactory : JsEngineFactory {
    override fun create(limits: JsLimits): JsEngine = QuickJsEngine(limits)
}
