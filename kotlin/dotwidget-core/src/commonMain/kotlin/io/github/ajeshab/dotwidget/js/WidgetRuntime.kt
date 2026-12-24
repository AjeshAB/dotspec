package io.github.ajeshab.dotwidget.js

import io.github.ajeshab.dotwidget.DotWidgetSpec
import io.github.ajeshab.dotwidget.DotWidgetJson
import io.github.ajeshab.dotwidget.DotWidgetValidator
import io.github.ajeshab.dotwidget.Issue
import io.github.ajeshab.dotwidget.Severity
import io.github.ajeshab.dotwidget.WidgetSize
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.Instant

/** What a host knows when it runs a widget: the moment, the phone and the user's settings. */
data class WidgetInput(
    val size: WidgetSize,
    val now: Instant = Clock.System.now(),
    /** IANA zone; null means the device's zone. */
    val zone: String? = null,
    /** Language for ctx.names: en, ml, hi or ta. */
    val lang: String = "en",
    val locale: String = "en",
    val dark: Boolean = false,
    val fontScale: Double = 1.0,
    /** android, ios or something else. */
    val platform: String = "unknown",
    /** True inside the host app (previews, games that tick), false on the home screen. */
    val inApp: Boolean = false,
    /** The user's values for the widget's params, by key. Missing ones use the defaults. */
    val params: JsonObject = JsonObject(emptyMap()),
    /** The widget's saved state, or null to start from initialState. */
    val state: JsonElement? = null,
    val system: SystemInfo = SystemInfo(),
    val weather: WidgetWeather? = null,
    val quote: WidgetQuote? = null,
    /** Why the last load() failed, shown to the widget as ctx.loadError. */
    val loadError: String? = null,
    val widthDp: Int? = null,
    val heightDp: Int? = null,
)

/** A drawn widget: the tree to cache and draw, and what went wrong on the way. */
data class RenderResult(
    /** The tree, when it passed the validator. */
    val spec: DotWidgetSpec?,
    /** Validator issues (errors stop the tree; warnings don't). */
    val issues: List<Issue>,
    /** Fixes the runtime made, like a clamped padding. */
    val warnings: List<ScriptWarning>,
    /** The script threw or ran too long. */
    val error: String? = null,
    /** The tree as JSON, ready to cache. */
    val json: String? = null,
) {
    val ok: Boolean get() = spec != null && error == null
    /** One line per problem, for logs and for the AI maker to fix. */
    fun problems(): List<String> = buildList {
        error?.let { add(it) }
        issues.filter { it.severity == Severity.ERROR }.forEach { add("${it.path} [${it.code}] ${it.message}") }
    }
}

/** The widget's state after an action or load. */
data class StateResult(val state: JsonElement, val warnings: List<ScriptWarning>)

/** What a host lets a widget reach. */
interface WidgetHost {
    /**
     * Fetches an https URL whose host the widget may reach (checked before this is called).
     * Return the status and body as text; keep bodies small (the default limit is 256 KB).
     */
    suspend fun fetch(url: String, headers: Map<String, String>): FetchResponse =
        FetchResponse(error = "This host gives widgets no network.")

    /**
     * Sends [request]: GET, or POST with a body. Hosts that only implement the GET [fetch] above
     * keep working for GET; a POST to them fails with a clear message.
     */
    suspend fun fetch(request: FetchRequest): FetchResponse =
        if (request.method == "GET" && request.body == null) fetch(request.url, request.headers)
        else FetchResponse(error = "This host can't send ${request.method} requests for widgets.")

    fun log(message: String) {}

    companion object {
        val None = object : WidgetHost {}
    }
}

/** One request from a widget, already checked: https, an allowed host, safe headers, a small body. */
data class FetchRequest(
    val url: String,
    /** GET or POST. */
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    /** The request body for POST, at most [WidgetSession.MAX_REQUEST_BODY] characters. */
    val body: String? = null,
)

@Serializable
data class FetchResponse(val status: Int = 0, val body: String = "", val error: String? = null)

/**
 * Runs JavaScript widgets: loads the runtime and the widget's source into a fresh engine, calls
 * one or more entry points, and closes the engine. Nothing runs while a widget is only drawn:
 * hosts cache the [RenderResult.json] tree and draw from it.
 *
 * ```
 * val runtime = WidgetRuntime(QuickJsEngineFactory)
 * val trees = runtime.session(source) { WidgetSize.entries.filter { info.supports(it) }.map { render(input(it)) } }
 * ```
 */
class WidgetRuntime(
    private val engines: JsEngineFactory,
    private val limits: JsLimits = JsLimits(),
    private val cache: BytecodeCache? = null,
) {
    /** Opens one engine for [source], runs [block], then closes it. */
    suspend fun <T> session(source: String, host: WidgetHost = WidgetHost.None, block: suspend WidgetSession.() -> T): T {
        val engine = engines.create(limits)
        try {
            val session = WidgetSession(engine, host, limits)
            session.boot(source, cache)
            return session.block()
        } finally {
            engine.close()
        }
    }

    suspend fun inspect(source: String): WidgetInfo = session(source) { info }

    /** Renders one size, the common case for a home-screen refresh. */
    suspend fun render(source: String, input: WidgetInput, host: WidgetHost = WidgetHost.None): RenderResult =
        try {
            session(source, host) { render(input) }
        } catch (e: WidgetScriptException) {
            RenderResult(null, emptyList(), emptyList(), e.message)
        }
}

/** Caches compiled scripts by a key the runtime makes from the engine version and the source. */
interface BytecodeCache {
    fun get(key: String): ByteArray?
    fun put(key: String, bytes: ByteArray)
}

/** One open engine with a widget loaded. Not thread-safe; use it from one coroutine. */
class WidgetSession internal constructor(
    private val engine: JsEngine,
    private val host: WidgetHost,
    private val limits: JsLimits,
) {
    private var input: String = "{}"
    private var fetches = 0
    private var params: JsonObject = JsonObject(emptyMap())
    private var uses: List<String> = emptyList()

    /** The widget's own description of itself. */
    lateinit var info: WidgetInfo
        private set

    internal suspend fun boot(source: String, cache: BytecodeCache?) {
        engine.function("__h_input") { input }
        engine.function("__h_log") { args -> host.log(args.firstOrNull().orEmpty().take(500)); null }
        engine.function("__h_dateParts") { args -> dateParts(args.getOrNull(0)?.toDoubleOrNull() ?: 0.0, args.getOrNull(1)) }
        engine.asyncFunction("__h_fetch") { args -> fetch(args.getOrNull(0).orEmpty(), args.getOrNull(1)) }
        run("globalThis.__host = { input: __h_input, log: __h_log, dateParts: __h_dateParts, fetch: __h_fetch }; 0", "host.js")
        load(RuntimeScripts.dotwidget, "dotwidget.js", cache)
        load(source, "widget.js", cache)
        val raw = call("__dotwidget.inspect()")
        info = json.decodeFromString(WidgetInfo.serializer(), raw)
        uses = info.uses
    }

    private suspend fun load(code: String, file: String, cache: BytecodeCache?) {
        if (cache != null) {
            val key = "${engine.bytecodeVersion}:${file}:${code.length}:${hash(code)}"
            // Compiling parses the script, so a syntax error is thrown here: guard it like a run.
            val bytes = cache.get(key) ?: guard(limits.callTimeoutMs) { engine.compile(code, file) }?.also { cache.put(key, it) }
            if (bytes != null) {
                guard(limits.callTimeoutMs) { engine.evalCompiled(bytes) }
                return
            }
        }
        run(code, file)
    }

    private suspend fun run(code: String, file: String): String? = guard(limits.callTimeoutMs) { engine.eval(code, file) }

    private suspend fun call(expr: String, timeout: Long = limits.callTimeoutMs): String =
        guard(timeout) { engine.eval(expr, "call.js") } ?: throw WidgetScriptException("The widget returned nothing.")

    private suspend fun <T> guard(timeout: Long, block: suspend () -> T): T = try {
        withTimeout(timeout) { block() }
    } catch (e: TimeoutCancellationException) {
        throw WidgetScriptException("The widget ran for more than $timeout ms.", e)
    } catch (e: WidgetScriptException) {
        throw e
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        throw WidgetScriptException(scriptError(e.message), e)
    }

    /** Draws one size. The tree is validated before it is returned. */
    suspend fun render(input: WidgetInput): RenderResult {
        val raw = try {
            this.input = encode(input)
            call("__dotwidget.render()")
        } catch (e: WidgetScriptException) {
            return RenderResult(null, emptyList(), emptyList(), e.message)
        }
        val obj = json.parseToJsonElement(raw).jsonObject
        val warnings = obj["warnings"]?.let { json.decodeFromJsonElement<List<ScriptWarning>>(it) }.orEmpty()
        val tree = obj["spec"] ?: return RenderResult(null, emptyList(), warnings, "render returned no tree.")
        val spec = try {
            DotWidgetJson.json.decodeFromJsonElement(DotWidgetSpec.serializer(), tree)
        } catch (e: Exception) {
            return RenderResult(null, listOf(Issue("$", "parse", e.message?.lineSequence()?.firstOrNull() ?: "Bad tree")), warnings)
        }
        val result = DotWidgetValidator.validate(spec)
        return RenderResult(spec.takeIf { result.isValid }, result.issues, warnings, json = DotWidgetJson.encode(spec).takeIf { result.isValid })
    }

    /** Runs a tap or tick action and returns the new state. */
    suspend fun action(input: WidgetInput, name: String, args: String? = null): StateResult {
        this.input = encode(input, extra = mapOf("action" to JsonPrimitive(name), "args" to JsonPrimitive(args ?: "{}")))
        return state(call("await __dotwidget.action()"))
    }

    /** Runs load(), which may fetch; returns the new state. */
    suspend fun load(input: WidgetInput): StateResult {
        fetches = 0
        params = input.params
        this.input = encode(input)
        return state(call("await __dotwidget.load()", limits.loadTimeoutMs))
    }

    /** Moments (epoch ms) when the widget wants to be drawn again. */
    suspend fun timeline(input: WidgetInput): List<Long> {
        this.input = encode(input)
        val obj = json.parseToJsonElement(call("__dotwidget.timeline()")).jsonObject
        return obj["times"]?.let { json.decodeFromJsonElement<List<Long>>(it) }.orEmpty()
    }

    private fun state(raw: String): StateResult {
        val obj = json.parseToJsonElement(raw).jsonObject
        val warnings = obj["warnings"]?.let { json.decodeFromJsonElement<List<ScriptWarning>>(it) }.orEmpty()
        return StateResult(obj["state"] ?: JsonObject(emptyMap()), warnings)
    }

    private fun encode(i: WidgetInput, extra: Map<String, JsonElement> = emptyMap()): String = buildJsonObject {
        put("size", i.size.id)
        put("now", i.now.toEpochMilliseconds())
        put("zone", i.zone ?: TimeZone.currentSystemDefault().id)
        put("lang", i.lang)
        put("locale", i.locale)
        put("dark", i.dark)
        put("fontScale", i.fontScale)
        put("platform", i.platform)
        put("inApp", i.inApp)
        put("params", i.params)
        i.state?.let { put("state", it) }
        put("system", json.encodeToJsonElement(SystemInfo.serializer(), i.system.only(uses)))
        if ("weather" in uses) i.weather?.let { put("weather", json.encodeToJsonElement(WidgetWeather.serializer(), it)) }
        if ("quote" in uses) i.quote?.let { put("quote", json.encodeToJsonElement(WidgetQuote.serializer(), it)) }
        i.loadError?.let { put("loadError", it) }
        i.widthDp?.let { put("width", it) }
        i.heightDp?.let { put("height", it) }
        extra.forEach { (k, v) -> put(k, v) }
    }.toString()

    private suspend fun fetch(url: String, options: String?): String {
        fun fail(msg: String) = json.encodeToString(FetchResponse.serializer(), FetchResponse(error = msg))
        val host = Regex("^https://([^/?#:]+)(:443)?([/?#]|$)").find(url)?.groupValues?.get(1)?.lowercase()
            ?: return fail("Widgets fetch https addresses only.")
        if (urlHost(url) != host || host !in info.allowedHosts(params)) return fail("$host is not one of the hosts this widget may reach.")
        if (++fetches > MAX_FETCHES) return fail("At most $MAX_FETCHES fetches per load.")
        val opts = runCatching { json.parseToJsonElement(options ?: "{}").jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val method = ((opts["method"] as? JsonPrimitive)?.content ?: "GET").uppercase()
        if (method !in METHODS) return fail("Widgets can GET or POST (got $method).")
        val body = (opts["body"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (body != null && method == "GET") return fail("A GET request has no body.")
        if (body != null && body.length > MAX_REQUEST_BODY) return fail("A request body is at most $MAX_REQUEST_BODY characters.")
        val headers = runCatching {
            (opts["headers"] as? JsonObject)
                ?.mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() }
                ?.filterKeys { it.lowercase() !in BLOCKED_HEADERS && HEADER_NAME.matches(it) }
                ?.filterValues { '\r' !in it && '\n' !in it }
        }.getOrNull().orEmpty()
        val request = FetchRequest(url, method, headers, body)
        val r = runCatching { this.host.fetch(request) }.getOrElse { FetchResponse(error = it.message ?: "fetch failed") }
        return json.encodeToString(FetchResponse.serializer(), r.copy(body = r.body.take(MAX_BODY)))
    }

    companion object {
        const val MAX_FETCHES = 4
        const val MAX_BODY = 256 * 1024
        const val MAX_REQUEST_BODY = 16 * 1024
        private val METHODS = setOf("GET", "POST")
        // Authorization is allowed: widgets send the person's own key (a Param.secret) to their API.
        private val BLOCKED_HEADERS = setOf(
            "cookie", "host", "proxy-authorization", "content-length", "connection", "transfer-encoding", "te", "upgrade", "trailer",
        )
        private val HEADER_NAME = Regex("^[A-Za-z0-9!#$%&'*+.^_`|~-]{1,64}$")

        internal val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

        /** Date parts in a zone, the way the runtime's __host.dateParts wants them. */
        fun dateParts(ms: Double, zone: String?): String {
            val tz = zone?.takeIf { it.isNotBlank() }?.let { runCatching { TimeZone.of(it) }.getOrNull() } ?: TimeZone.currentSystemDefault()
            val instant = Instant.fromEpochMilliseconds(ms.toLong())
            val t = instant.toLocalDateTime(tz)
            val offset = tz.offsetAt(instant).totalSeconds / 60
            return buildJsonObject {
                put("year", t.year); put("month", t.month.number); put("day", t.day)
                put("hour", t.hour); put("minute", t.minute); put("second", t.second)
                put("weekday", t.dayOfWeek.isoDayNumber); put("offset", offset)
            }.toString()
        }

        private fun hash(s: String): String {
            var h = 1125899906842597L
            for (c in s) h = 31 * h + c.code
            return h.toULong().toString(16)
        }
    }
}

/**
 * One readable line for an engine error: its first line, plus where it happened in the widget's
 * own script when the engine's stack says so, like
 * "SyntaxError: expecting ')' (widget.js line 67, column 7)". People editing code and the AI
 * maker's retry both need the line; frames in the runtime (dotwidget.js) are left out.
 */
internal fun scriptError(message: String?): String {
    val lines = message?.lines().orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
    val head = lines.firstOrNull()?.take(300) ?: return "The widget's script failed."
    if (WIDGET_FILE in head) return head
    val at = lines.drop(1).firstNotNullOfOrNull { WIDGET_FRAME.find(it) } ?: return head
    return "$head ($WIDGET_FILE line ${at.groupValues[1]}, column ${at.groupValues[2]})"
}

private const val WIDGET_FILE = "widget.js"
private val WIDGET_FRAME = Regex("""widget\.js:(\d+):(\d+)""")
