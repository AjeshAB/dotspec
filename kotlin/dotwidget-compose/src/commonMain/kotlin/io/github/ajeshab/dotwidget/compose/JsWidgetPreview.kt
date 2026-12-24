package io.github.ajeshab.dotwidget.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ajeshab.dotwidget.DeviceSnapshot
import io.github.ajeshab.dotwidget.DotWidgetSpec
import io.github.ajeshab.dotwidget.QuoteSnapshot
import io.github.ajeshab.dotwidget.TapAction
import io.github.ajeshab.dotwidget.TapKind
import io.github.ajeshab.dotwidget.WeatherSnapshot
import io.github.ajeshab.dotwidget.WidgetSize
import io.github.ajeshab.dotwidget.js.RenderResult
import io.github.ajeshab.dotwidget.js.SystemInfo
import io.github.ajeshab.dotwidget.js.WidgetInfo
import io.github.ajeshab.dotwidget.js.WidgetInput
import io.github.ajeshab.dotwidget.js.WidgetQuote
import io.github.ajeshab.dotwidget.js.WidgetRuntime
import io.github.ajeshab.dotwidget.js.WidgetScriptException
import io.github.ajeshab.dotwidget.js.WidgetWeather
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock

/**
 * A JavaScript widget, live in the app: it renders with [runtime], runs actions when a button is
 * tapped (when [interactive]), and ticks games that ask for it. Sheet and app taps go to [onTap].
 * The new state after each action goes to [onState] so the host can keep it.
 */
@Composable
fun JsWidgetPreview(
    source: String,
    size: WidgetSize,
    runtime: WidgetRuntime,
    modifier: Modifier = Modifier,
    params: JsonObject = JsonObject(emptyMap()),
    system: SystemInfo = SystemInfo(),
    weather: WidgetWeather? = null,
    quote: WidgetQuote? = null,
    state: JsonElement? = null,
    onState: (JsonElement) -> Unit = {},
    interactive: Boolean = false,
    dark: Boolean = false,
    platform: String = "unknown",
    cellDp: Int = 76,
    images: (String) -> ImageBitmap? = { null },
    onTap: ((TapAction) -> Unit)? = null,
    onResult: (RenderResult) -> Unit = {},
) {
    var spec by remember { mutableStateOf<DotWidgetSpec?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<WidgetInfo?>(null) }
    var current by remember(source) { mutableStateOf(state) }
    val lock = remember { Mutex() }
    val scope = rememberCoroutineScope()

    fun input() = WidgetInput(
        size = size, now = Clock.System.now(), dark = dark, platform = platform, inApp = true,
        params = params, state = current, system = system, weather = weather, quote = quote,
    )

    suspend fun run(action: Pair<String, String?>?) = lock.withLock {
        try {
            runtime.session(source) {
                info = this.info
                if (action != null) {
                    current = action(input(), action.first, action.second).state
                    current?.let(onState)
                }
                val r = render(input())
                onResult(r)
                if (r.ok) { spec = r.spec; error = null } else error = r.problems().firstOrNull()
            }
        } catch (e: WidgetScriptException) {
            error = e.message
        }
    }

    LaunchedEffect(source, size, params, system, weather, quote, dark) { run(null) }

    val tick = info?.tick ?: 0
    if (interactive && tick > 0 && info?.actions?.contains("tick") == true) {
        LaunchedEffect(source, tick) {
            while (true) {
                delay(tick.toLong())
                run("tick" to null)
            }
        }
    }

    val shown = spec
    if (shown == null) {
        Box(
            modifier.size((size.columns * cellDp).dp, (size.rows * cellDp).dp).background(Color(0xFF101014)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(error ?: "", style = TextStyle(color = Color(0xFFF5F5F0), fontSize = 12.sp))
        }
        return
    }
    val device = DeviceSnapshot(
        now = Clock.System.now(),
        zone = TimeZone.currentSystemDefault(),
        batteryLevel = system.battery?.level,
        charging = system.battery?.charging == true,
        weather = weather?.let { WeatherSnapshot(it.temp, it.high, it.low, it.condition, it.icon, it.place) },
        quote = quote?.let { QuoteSnapshot(it.text, it.author) },
    )
    DotWidgetPreview(
        spec = shown, device = device, modifier = modifier, cellDp = cellDp, images = images,
        interactive = interactive,
        onTap = { t ->
            val name = t.name
            if (t.kind == TapKind.ACTION && name != null) scope.launch { run(name to t.args) }
            else onTap?.invoke(t)
        },
    )
}
