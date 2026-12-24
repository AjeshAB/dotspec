package io.github.ajeshab.dotwidget.glance

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.currentState
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ajeshab.dotwidget.ContainerNode
import io.github.ajeshab.dotwidget.DeviceSnapshot
import io.github.ajeshab.dotwidget.DotWidgetSpec
import io.github.ajeshab.dotwidget.ImageNode
import io.github.ajeshab.dotwidget.Node
import io.github.ajeshab.dotwidget.QuoteSnapshot
import io.github.ajeshab.dotwidget.TapAction
import io.github.ajeshab.dotwidget.TapKind
import io.github.ajeshab.dotwidget.WeatherSnapshot
import io.github.ajeshab.dotwidget.WidgetSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A home-screen widget that shows a JavaScript widget from [JsWidgets]' store. It never runs
 * JavaScript while it draws: it draws the trees [JsWidgets] cached, and only renders first when
 * there is no tree yet. Buttons run the widget's actions through [JsActionCallback].
 *
 * Glance keeps a widget's session (its composition) alive for a while after it draws, and while
 * it lives, update() recomposes instead of calling [provideGlance] again. So the trees are read
 * again inside the composition whenever [JsWidgets] bumps the widget's revision (after a tap, a
 * timeline moment or a refresh); without that, taps in that window would show the old board.
 *
 * ```
 * class MyWidget : JsAppWidget()
 * class MyWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = MyWidget() }
 * // Application.onCreate: JsWidgets.install(this, myStore, listOf(MyWidget()))
 * ```
 */
abstract class JsAppWidget : GlanceAppWidget() {
    /** A fixed size for every placed widget, or null to follow the launcher's size. */
    open val fixedSize: WidgetSize? = null

    override val sizeMode: SizeMode
        get() = if (fixedSize != null) SizeMode.Single else SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    /** What a tap does where the widget has no tap of its own: usually opening your app. */
    open fun onClick(context: Context, id: GlanceId): Action? = null

    /** Sheet and app taps, usually a launch of your own activity. Actions are handled here. */
    open fun tapAction(context: Context, id: GlanceId): ((TapAction) -> Action?)? = null

    /** Pictures for image nodes, by key. */
    open suspend fun image(context: Context, key: String): Bitmap? = null

    /** The revision lives in Glance's preferences state, so this widget always uses it. */
    final override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val first = readFrame(context, appWidgetId)
        val click = onClick(context, id)
        val hostTap = tapAction(context, id)
        val tap: (TapAction) -> Action = { t ->
            when (t.kind) {
                TapKind.ACTION -> actionRunCallback<JsActionCallback>(
                    actionParametersOf(JsActionCallback.KeyName to t.name.orEmpty(), JsActionCallback.KeyArgs to (t.args ?: "{}")),
                )
                TapKind.NONE -> actionRunCallback<NoOpCallback>()
                TapKind.OPEN -> click ?: actionRunCallback<NoOpCallback>()
                else -> hostTap?.invoke(t) ?: click ?: actionRunCallback<NoOpCallback>()
            }
        }
        provideContent {
            val revision = currentState(JsWidgets.RevisionKey) ?: 0L
            val drawnAt = remember { revision }
            // A newer revision means new trees in the cache: read them again for this session.
            val shown by produceState(first, revision) {
                if (revision != drawnAt) value = withContext(Dispatchers.IO) { readFrame(context, appWidgetId) }
            }
            val want = fixedSize ?: bucket(LocalSize.current)
            val spec = pick(shown.trees, want)
            if (spec == null) Empty(click) else DotWidgetGlanceRenderer(context, spec, shown.device, click, shown.images, tap).Content()
        }
    }

    /** What one drawing needs: the cached trees, the device's values and the pictures. */
    private class Frame(val trees: Map<WidgetSize, DotWidgetSpec?>, val device: DeviceSnapshot, val images: Map<String, Bitmap>)

    private suspend fun readFrame(context: Context, appWidgetId: Int): Frame {
        val store = JsWidgets.requireStore()
        val record = store.widgetFor(context, appWidgetId)
        if (record != null && JsWidgets.cachedKey(context, appWidgetId) != record.key) JsWidgets.render(context, appWidgetId)
        val trees = WidgetSize.entries.associateWith { JsWidgets.tree(context, appWidgetId, it) }
        val weather = store.weather(context)
        val quote = store.quote(context)
        val device = AndroidDevice.snapshot(
            context,
            weather = weather?.let { WeatherSnapshot(it.temp, it.high, it.low, it.condition, it.icon, it.place) },
            quote = quote?.let { QuoteSnapshot(it.text, it.author) },
        )
        val images = buildMap<String, Bitmap> {
            trees.values.filterNotNull().flatMap { imageKeys(it.root) }.toSet().forEach { key -> image(context, key)?.let { put(key, it) } }
        }
        return Frame(trees, device, images)
    }

    /** Shown before the first tree exists, or when the widget can't be drawn. */
    @Composable
    open fun Empty(onClick: Action?) {
        var m = GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFF101014))).padding(12.dp)
        onClick?.let { m = m.clickable(it) }
        Box(modifier = m, contentAlignment = Alignment.Center) {
            Text(
                text = "Tap to choose a widget",
                style = TextStyle(color = ColorProvider(Color(0xFFF5F5F0)), fontSize = 13.sp, textAlign = TextAlign.Center),
            )
        }
    }

    private fun pick(trees: Map<WidgetSize, DotWidgetSpec?>, want: WidgetSize): DotWidgetSpec? {
        trees[want]?.let { return it }
        // The closest size the widget has: large falls back to medium, then small.
        val order = when (want) {
            WidgetSize.LARGE -> listOf(WidgetSize.MEDIUM, WidgetSize.SMALL)
            WidgetSize.MEDIUM -> listOf(WidgetSize.SMALL, WidgetSize.LARGE)
            WidgetSize.SMALL -> listOf(WidgetSize.MEDIUM, WidgetSize.LARGE)
        }
        return order.firstNotNullOfOrNull { trees[it] }
    }

    private fun bucket(size: DpSize): WidgetSize = when {
        size.width >= 250.dp && size.height >= 250.dp -> WidgetSize.LARGE
        size.width >= 250.dp -> WidgetSize.MEDIUM
        else -> WidgetSize.SMALL
    }

    private fun imageKeys(node: Node): Set<String> = when (node) {
        is ImageNode -> setOf(node.src)
        is ContainerNode -> node.children.flatMapTo(mutableSetOf()) { imageKeys(it) }
        else -> emptySet()
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)
    }
}

/** A tap that does nothing, for boxes whose tap says none. */
class NoOpCallback : androidx.glance.appwidget.action.ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) = Unit
}
