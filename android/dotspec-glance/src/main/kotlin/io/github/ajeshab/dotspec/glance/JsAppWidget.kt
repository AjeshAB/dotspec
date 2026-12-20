package io.github.ajeshab.dotspec.glance

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ajeshab.dotspec.ContainerNode
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.ImageNode
import io.github.ajeshab.dotspec.Node
import io.github.ajeshab.dotspec.QuoteSnapshot
import io.github.ajeshab.dotspec.TapAction
import io.github.ajeshab.dotspec.TapKind
import io.github.ajeshab.dotspec.WeatherSnapshot
import io.github.ajeshab.dotspec.WidgetSize

/**
 * A home-screen widget that shows a JavaScript widget from [JsWidgets]' store. It never runs
 * JavaScript while it draws: it draws the trees [JsWidgets] cached, and only renders first when
 * there is no tree yet. Buttons run the widget's actions through [JsActionCallback].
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

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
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
        val click = onClick(context, id)
        val hostTap = tapAction(context, id)
        val images = buildMap<String, Bitmap> {
            trees.values.filterNotNull().flatMap { imageKeys(it.root) }.toSet().forEach { key -> image(context, key)?.let { put(key, it) } }
        }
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
            val want = fixedSize ?: bucket(LocalSize.current)
            val spec = pick(trees, want)
            if (spec == null) Empty(click) else DotSpecGlanceRenderer(context, spec, device, click, images, tap).Content()
        }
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

    private fun pick(trees: Map<WidgetSize, DotSpec?>, want: WidgetSize): DotSpec? {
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
