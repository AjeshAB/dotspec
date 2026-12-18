package io.github.ajeshab.dotspec.glance

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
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
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.ContainerNode
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.GameMove
import io.github.ajeshab.dotspec.GameState
import io.github.ajeshab.dotspec.ImageNode
import io.github.ajeshab.dotspec.HtmlNode
import io.github.ajeshab.dotspec.TapAction
import io.github.ajeshab.dotspec.Node

/**
 * A ready-made Glance widget that shows one DotSpec. Subclass it, say where the spec comes
 * from, and register a [androidx.glance.appwidget.GlanceAppWidgetReceiver] for it:
 *
 * ```
 * class MyWidget : DotSpecAppWidget() {
 *     override suspend fun loadSpec(context: Context, id: GlanceId): DotSpec? =
 *         mySpecStore.specFor(id)
 * }
 * class MyWidgetReceiver : GlanceAppWidgetReceiver() {
 *     override val glanceAppWidget = MyWidget()
 * }
 * ```
 *
 * Text with clock bindings ticks on its own (it is drawn with TextClock). Call
 * `update(context, id)` when anything else should change, for example from WorkManager
 * every 15 to 30 minutes, at midnight, or when your cached weather changes.
 */
abstract class DotSpecAppWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Single

    /** The spec this placed widget shows, or null to show [Empty]. Validate before returning it. */
    abstract suspend fun loadSpec(context: Context, id: GlanceId): DotSpec?

    /** Device data for bindings. Override to add cached weather or a quote. */
    open suspend fun device(context: Context): DeviceSnapshot = AndroidDevice.snapshot(context)

    /**
     * The picture for an image node's src key, or null to show a muted placeholder. DotSpec
     * never loads pictures from the network; your app decides what each key means (a photo
     * the user picked, a contact's avatar, album art). Keep them small: the renderer scales
     * each one to its box before handing it to the launcher.
     */
    open suspend fun image(context: Context, key: String): Bitmap? = null

    /** What a tap does. Null makes the widget ignore taps. */
    open fun onClick(context: Context, id: GlanceId): Action? = null

    /** The saved game for this placed widget's game node, if the spec has one. */
    open suspend fun game(context: Context, id: GlanceId): GameState? = null

    /**
     * What a game button does. Return an action (usually actionRunCallback) that steps the
     * saved game with Games.step and calls update; null leaves the buttons inactive.
     */
    open fun gameAction(context: Context, id: GlanceId): ((GameMove) -> Action)? = null

    /**
     * What a v3 tap action does: usually a launch of your own activity with the action as
     * extras, which then shows the sheet or opens the other app. Null leaves taps to [onClick].
     */
    open fun tapAction(context: Context, id: GlanceId): ((TapAction) -> Action)? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val spec = loadSpec(context, id)
        val device = device(context)
        val click = onClick(context, id)
        val game = spec?.let { game(context, id) }
        val gameAction = gameAction(context, id)
        val tapAction = tapAction(context, id)
        val images = buildMap<String, Bitmap> {
            spec?.root?.let { root -> imageKeys(root).forEach { key -> image(context, key)?.let { put(key, it) } } }
        }
        provideContent {
            if (spec == null) Empty(click) else DotSpecGlanceRenderer(context, spec, device, click, images, game, gameAction, tapAction).Content()
        }
    }

    /** Shown when [loadSpec] returns null. */
    @Composable
    open fun Empty(onClick: Action?) {
        var m = GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFF101014))).padding(12.dp)
        onClick?.let { m = m.clickable(it) }
        Box(modifier = m, contentAlignment = Alignment.Center) {
            Text(
                text = "No widget design yet",
                style = TextStyle(color = ColorProvider(Color(0xFFF5F5F0)), fontSize = 13.sp, textAlign = TextAlign.Center),
            )
        }
    }

    private fun imageKeys(node: Node): Set<String> = when (node) {
        is ImageNode -> setOf(node.src)
        is HtmlNode -> setOf("html")
        is ContainerNode -> node.children.flatMapTo(mutableSetOf()) { imageKeys(it) }
        else -> emptySet()
    }
}
