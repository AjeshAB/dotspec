package io.github.ajeshab.dotwidget.glance

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.datastore.preferences.core.longPreferencesKey
import io.github.ajeshab.dotwidget.DotWidgetSpec
import io.github.ajeshab.dotwidget.DotWidgetJson
import io.github.ajeshab.dotwidget.WidgetSize
import io.github.ajeshab.dotwidget.js.BytecodeCache
import io.github.ajeshab.dotwidget.js.FetchRequest
import io.github.ajeshab.dotwidget.js.FetchResponse
import io.github.ajeshab.dotwidget.js.WidgetHost
import io.github.ajeshab.dotwidget.js.WidgetInfo
import io.github.ajeshab.dotwidget.js.WidgetInput
import io.github.ajeshab.dotwidget.js.WidgetQuote
import io.github.ajeshab.dotwidget.js.WidgetRuntime
import io.github.ajeshab.dotwidget.js.WidgetScriptException
import io.github.ajeshab.dotwidget.js.WidgetWeather
import io.github.ajeshab.dotwidget.quickjs.QuickJsEngineFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.time.Clock

/** One placed JavaScript widget, as the host app stores it. */
data class JsWidgetRecord(
    /** Changes whenever the source changes, e.g. the widget's id and version. */
    val key: String,
    val source: String,
    /** The user's values for the widget's params. */
    val params: JsonObject = JsonObject(emptyMap()),
    /** The saved state, or null for the widget's initialState. */
    val state: JsonElement? = null,
)

/** Where the host app keeps the widgets placed on the home screen. */
interface JsWidgetStore {
    /** The widget a placed app widget shows, or null for none. */
    suspend fun widgetFor(context: Context, appWidgetId: Int): JsWidgetRecord?

    /** Called after an action or load changes a widget's state. */
    suspend fun saveState(context: Context, appWidgetId: Int, key: String, state: JsonElement)

    /** Weather the host keeps, for widgets that use "weather". */
    suspend fun weather(context: Context): WidgetWeather? = null

    /** The quote of the day, for widgets that use "quote". */
    suspend fun quote(context: Context): WidgetQuote? = null

    /** Lets fetch run. Return false to keep every widget offline. */
    fun allowNetwork(context: Context): Boolean = true
}

/**
 * Runs JavaScript home-screen widgets on Android. JavaScript runs only here, in short sessions:
 * when a widget is first drawn, after a tap, when its timeline or refresh comes due, or when the
 * host asks. Each run renders every size the widget can show, caches the trees in files, and
 * closes the engine; [JsAppWidget] then draws from the cache without running anything.
 *
 * Call [install] once from Application.onCreate.
 */
object JsWidgets {
    private const val TAG = "DotWidgetJs"
    @Volatile private var store: JsWidgetStore? = null
    @Volatile private var widgets: List<GlanceAppWidget> = emptyList()
    @Volatile private var runtime: WidgetRuntime? = null
    private val lock = Mutex()
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Bumped in a placed widget's Glance state each time its cached trees change. [JsAppWidget]
     * reads the trees again when it changes, because Glance doesn't call provideGlance again
     * while the widget's session is still running.
     */
    val RevisionKey = longPreferencesKey("dotwidget_revision")

    /**
     * [widgets] are the GlanceAppWidget instances whose placed widgets show JavaScript widgets,
     * so a tap or a timeline entry can redraw the right one.
     */
    fun install(context: Context, store: JsWidgetStore, widgets: List<GlanceAppWidget>) {
        this.store = store
        this.widgets = widgets
        moveFromOldName(context)
        runtime = WidgetRuntime(QuickJsEngineFactory, cache = FileBytecodeCache(File(context.filesDir, "dotwidget/bytecode")))
    }

    internal fun requireStore() = store ?: error("Call JsWidgets.install from Application.onCreate")
    private fun runtime() = runtime ?: error("Call JsWidgets.install from Application.onCreate")

    /** The cached tree for one size, if it was drawn for the widget the store has now. */
    fun tree(context: Context, appWidgetId: Int, size: WidgetSize, key: String? = null): DotWidgetSpec? {
        val dir = treeDir(context)
        val meta = File(dir, "$appWidgetId.key")
        if (key != null && (!meta.exists() || meta.readText() != key)) return null
        val f = File(dir, "$appWidgetId-${size.id}.json")
        if (!f.exists()) return null
        return (DotWidgetJson.parse(f.readText()) as? DotWidgetJson.ParseResult.Ok)?.spec
    }

    /** Sizes the cached widget can show, best first for [size]. */
    fun cachedSizes(context: Context, appWidgetId: Int): List<WidgetSize> =
        WidgetSize.entries.filter { File(treeDir(context), "$appWidgetId-${it.id}.json").exists() }

    /** The key the cache was drawn for. */
    fun cachedKey(context: Context, appWidgetId: Int): String? =
        File(treeDir(context), "$appWidgetId.key").takeIf { it.exists() }?.readText()

    /** Forget a widget that was removed from the home screen. */
    fun forget(context: Context, appWidgetId: Int) {
        treeDir(context).listFiles { f -> f.name.startsWith("$appWidgetId-") || f.name.startsWith("$appWidgetId.") }?.forEach { it.delete() }
        prefs(context).edit().remove("load_$appWidgetId").apply()
    }

    /**
     * Draws a widget again: runs load() first when [load] is set or its refresh is due, then
     * renders every size it supports and saves the trees. Returns false if it failed.
     */
    suspend fun render(context: Context, appWidgetId: Int, load: Boolean = false): Boolean = lock.withLock {
        val record = requireStore().widgetFor(context, appWidgetId) ?: return@withLock false
        session(context, appWidgetId, record) { state ->
            var s = state
            val due = info.hasLoad && (load || loadDue(context, appWidgetId, info))
            var loadError: String? = null
            if (due) {
                try {
                    s = load(input(context, record, info, WidgetSize.SMALL, s)).state
                    requireStore().saveState(context, appWidgetId, record.key, s)
                    prefs(context).edit().putLong("load_$appWidgetId", System.currentTimeMillis()).apply()
                } catch (e: WidgetScriptException) {
                    loadError = e.message
                    Log.w(TAG, "load failed for $appWidgetId: ${e.message}")
                }
            }
            saveTrees(context, appWidgetId, record, s, loadError)
            true
        } ?: false
    }

    /** Runs a tap action, saves the new state and draws the widget again. */
    suspend fun action(context: Context, appWidgetId: Int, name: String, args: String?): Boolean = lock.withLock {
        val record = requireStore().widgetFor(context, appWidgetId) ?: return@withLock false
        session(context, appWidgetId, record) { state ->
            val size = cachedSizes(context, appWidgetId).firstOrNull() ?: info.sizes.first()
            val next = action(input(context, record, info, size, state), name, args).state
            requireStore().saveState(context, appWidgetId, record.key, next)
            saveTrees(context, appWidgetId, record, next, null)
            true
        } ?: false
    }

    /** Redraws every placed widget of the installed GlanceAppWidgets. */
    suspend fun renderAll(context: Context, load: Boolean = false) {
        val manager = GlanceAppWidgetManager(context)
        widgets.forEach { w ->
            manager.getGlanceIds(w.javaClass).forEach { id ->
                render(context, manager.getAppWidgetId(id), load)
                redraw(context, w, id)
            }
        }
    }

    /** Asks Glance to draw one placed widget from its cache. */
    suspend fun update(context: Context, appWidgetId: Int) {
        val manager = GlanceAppWidgetManager(context)
        val id = manager.getGlanceIdBy(appWidgetId)
        widgets.forEach { w -> if (id in manager.getGlanceIds(w.javaClass)) redraw(context, w, id) }
    }

    /** Marks the cached trees as new for a running session, then asks Glance to draw. */
    private suspend fun redraw(context: Context, widget: GlanceAppWidget, id: GlanceId) {
        if (widget is JsAppWidget) updateAppWidgetState(context, id) { prefs -> prefs[RevisionKey] = (prefs[RevisionKey] ?: 0L) + 1 }
        widget.update(context, id)
    }

    private suspend fun <T> session(
        context: Context,
        appWidgetId: Int,
        record: JsWidgetRecord,
        block: suspend io.github.ajeshab.dotwidget.js.WidgetSession.(state: JsonElement) -> T,
    ): T? = withContext(Dispatchers.Default) {
        try {
            runtime().session(record.source, host(context)) { block(record.state ?: info.initialState) }
        } catch (e: WidgetScriptException) {
            Log.w(TAG, "widget $appWidgetId failed: ${e.message}")
            null
        }
    }

    private suspend fun io.github.ajeshab.dotwidget.js.WidgetSession.saveTrees(
        context: Context, appWidgetId: Int, record: JsWidgetRecord, state: JsonElement, loadError: String?,
    ) {
        val dir = treeDir(context)
        val sizes = info.sizes
        sizes.forEach { size ->
            val r = render(input(context, record, info, size, state).copy(loadError = loadError))
            val file = File(dir, "$appWidgetId-${size.id}.json")
            if (r.json != null) file.writeText(r.json!!) else Log.w(TAG, "widget $appWidgetId $size: ${r.problems()}")
        }
        WidgetSize.entries.filter { it !in sizes }.forEach { File(dir, "$appWidgetId-${it.id}.json").delete() }
        File(dir, "$appWidgetId.key").writeText(record.key)
        if (info.hasTimeline) {
            val times = runCatching { timeline(input(context, record, info, sizes.first(), state)) }.getOrDefault(emptyList())
            schedule(context, appWidgetId, times.firstOrNull())
        }
    }

    private suspend fun input(context: Context, record: JsWidgetRecord, info: WidgetInfo, size: WidgetSize, state: JsonElement?): WidgetInput {
        val store = requireStore()
        val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return WidgetInput(
            size = size,
            now = Clock.System.now(),
            lang = context.resources.configuration.locales[0].language.takeIf { it in setOf("ml", "hi", "ta") } ?: "en",
            locale = context.resources.configuration.locales[0].toLanguageTag(),
            dark = dark,
            fontScale = context.resources.configuration.fontScale.toDouble(),
            platform = "android",
            params = record.params,
            state = state,
            system = AndroidSystemInfo.read(context, info.uses),
            weather = if (info.uses("weather")) store.weather(context) else null,
            quote = if (info.uses("quote")) store.quote(context) else null,
        )
    }

    private fun loadDue(context: Context, appWidgetId: Int, info: WidgetInfo): Boolean {
        val last = prefs(context).getLong("load_$appWidgetId", 0)
        return info.refresh > 0 && System.currentTimeMillis() - last >= info.refresh * 60_000L
    }

    private fun schedule(context: Context, appWidgetId: Int, at: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, JsTimelineReceiver::class.java).putExtra(JsTimelineReceiver.EXTRA_ID, appWidgetId)
        val pi = PendingIntent.getBroadcast(context, appWidgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (at == null) { am.cancel(pi); return }
        // Inexact on purpose: no exact-alarm permission, and the launcher batches redraws anyway.
        val delay = (at - System.currentTimeMillis()).coerceAtLeast(60_000)
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + delay, pi)
    }

    private fun host(context: Context) = object : WidgetHost {
        override suspend fun fetch(url: String, headers: Map<String, String>): FetchResponse = fetch(FetchRequest(url, "GET", headers))

        override suspend fun fetch(request: FetchRequest): FetchResponse {
            if (!requireStore().allowNetwork(context)) return FetchResponse(error = "Network is off for widgets.")
            return withContext(Dispatchers.IO) { http(request) }
        }

        override fun log(message: String) { Log.d(TAG, message) }
    }

    /** GET or POST, no redirects (a redirect could leave the widget's hosts), small bodies. */
    fun http(request: FetchRequest): FetchResponse {
        val conn = URL(request.url).openConnection() as HttpURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.requestMethod = request.method
            conn.setRequestProperty("User-Agent", "DotWidget-Widget")
            request.headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            request.body?.let { body ->
                val bytes = body.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { s ->
                val buf = ByteArray(io.github.ajeshab.dotwidget.js.WidgetSession.MAX_BODY)
                var n = 0
                while (n < buf.size) { val r = s.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                String(buf, 0, n, Charsets.UTF_8)
            }.orEmpty()
            FetchResponse(code, body)
        } catch (e: Exception) {
            FetchResponse(error = e.message ?: "fetch failed")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * The engine was called DotSpec before 0.2.0 and kept its files under that name. Moves them
     * once, so widgets placed before the rename keep their drawings until their next refresh.
     */
    private fun moveFromOldName(context: Context) {
        try {
            val old = File(context.filesDir, OLD_NAME)
            val new = File(context.filesDir, "dotwidget")
            if (old.isDirectory && !new.exists()) old.renameTo(new)
            val oldPrefs = context.getSharedPreferences("${OLD_NAME}_js", Context.MODE_PRIVATE)
            val all = oldPrefs.all
            if (all.isNotEmpty()) {
                val edit = prefs(context).edit()
                for ((k, v) in all) if (v is Long) edit.putLong(k, v)
                edit.apply()
                oldPrefs.edit().clear().apply()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't move files from the old engine name", e)
        }
    }

    /** The engine's name before 0.2.0, in file, preference and intent keys it wrote then. */
    internal const val OLD_NAME = "dotspec"

    private fun treeDir(context: Context) = File(context.filesDir, "dotwidget/trees").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("dotwidget_js", Context.MODE_PRIVATE)
}

/** Compiled scripts in files, so QuickJS parses a widget once instead of on every run. */
class FileBytecodeCache(private val dir: File) : BytecodeCache {
    init { dir.mkdirs() }
    private fun file(key: String): File {
        val hex = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, hex.take(32) + ".qjsc")
    }
    override fun get(key: String): ByteArray? = file(key).takeIf { it.exists() }?.readBytes()
    override fun put(key: String, bytes: ByteArray) {
        // Keep the cache small: at most 64 compiled scripts.
        dir.listFiles()?.takeIf { it.size >= 64 }?.sortedBy { it.lastModified() }?.take(16)?.forEach { it.delete() }
        file(key).writeBytes(bytes)
    }
}

/** Runs a JavaScript action from a tap on the home screen. */
class JsActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        // Buttons drawn before 0.2.0 still carry the old key names until their widget redraws.
        val name = parameters[KeyName] ?: parameters[OldKeyName] ?: return
        val args = parameters[KeyArgs] ?: parameters[OldKeyArgs]
        if (JsWidgets.action(context, id, name, args)) JsWidgets.update(context, id)
    }

    companion object {
        val KeyName = ActionParameters.Key<String>("dotwidget_action")
        val KeyArgs = ActionParameters.Key<String>("dotwidget_args")
        private val OldKeyName = ActionParameters.Key<String>("${JsWidgets.OLD_NAME}_action")
        private val OldKeyArgs = ActionParameters.Key<String>("${JsWidgets.OLD_NAME}_args")
    }
}

/** Redraws a widget when its timeline comes due. */
class JsTimelineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, intent.getIntExtra("${JsWidgets.OLD_NAME}_widget_id", -1)).takeIf { it >= 0 } ?: return
        val pending = goAsync()
        val app = context.applicationContext
        JsWidgets.scope.launch {
            try {
                if (JsWidgets.render(app, id)) JsWidgets.update(app, id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "dotwidget_widget_id"
    }
}
