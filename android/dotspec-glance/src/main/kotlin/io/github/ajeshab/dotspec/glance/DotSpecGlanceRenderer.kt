package io.github.ajeshab.dotspec.glance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.LocalSize
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.action.Action
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ajeshab.dotspec.Align
import io.github.ajeshab.dotspec.BindingResolver
import io.github.ajeshab.dotspec.ChartNode
import io.github.ajeshab.dotspec.ClockNode
import io.github.ajeshab.dotspec.ClockSource
import io.github.ajeshab.dotspec.ClockText
import io.github.ajeshab.dotspec.Colors
import io.github.ajeshab.dotspec.ColumnNode
import io.github.ajeshab.dotspec.ContainerNode
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.DotMatrixFont
import io.github.ajeshab.dotspec.DotMatrixNode
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.FontToken
import io.github.ajeshab.dotspec.GameMove
import io.github.ajeshab.dotspec.GameNode
import io.github.ajeshab.dotspec.GameState
import io.github.ajeshab.dotspec.Games
import io.github.ajeshab.dotspec.Geometry
import io.github.ajeshab.dotspec.GridNode
import io.github.ajeshab.dotspec.HtmlNode
import io.github.ajeshab.dotspec.TapAction
import io.github.ajeshab.dotspec.IconNode
import io.github.ajeshab.dotspec.ImageNode
import io.github.ajeshab.dotspec.Node
import io.github.ajeshab.dotspec.ProgressKind
import io.github.ajeshab.dotspec.ProgressNode
import io.github.ajeshab.dotspec.RowNode
import io.github.ajeshab.dotspec.ShapeKind
import io.github.ajeshab.dotspec.ShapeNode
import io.github.ajeshab.dotspec.SpacerNode
import io.github.ajeshab.dotspec.StackAlign
import io.github.ajeshab.dotspec.StackNode
import io.github.ajeshab.dotspec.TextNode
import io.github.ajeshab.dotspec.insets

/**
 * Draws a validated [DotSpec] as Glance composables inside an app widget.
 * Validate specs with [io.github.ajeshab.dotspec.DotSpecValidator] before you render them.
 *
 * Mapping notes:
 * - column/row/stack map to Column/Row/Box; gap becomes Spacers between children.
 * - grow (and spacers without size) use defaultWeight() in the parent's scope.
 * - Text with a clock binding is a real TextClock (via AndroidRemoteViews), so the time
 *   ticks every minute without spending the widget's refresh budget.
 * - Rings, arcs and dots are bitmaps; bars are LinearProgressIndicator, segmented bars a Row.
 * - v2 charts, grids, dot-matrix text, gradients and images are bitmaps drawn at refresh time.
 *   Dot-matrix text with a clock binding is the exception: it is a TextClock in Doto, a
 *   dot-matrix font, so it ticks every minute like clock text (unlit dots are not drawn).
 * - Analog clocks are a real AnalogClock on Android 12+ and tick by themselves; older
 *   launchers get a picture of the clock at refresh time.
 * - Borders are a box in the border colour around the content.
 * - cornerRadius only clips on Android 12+; older launchers show square corners, except for
 *   gradients and images, whose corners are drawn into the bitmap.
 * - Text weight comes in three steps: normal, medium and bold.
 * - A game node is a picture of the board in [game] (or a new game) with its score and a row
 *   of buttons. Each button runs [gameAction] for its move; the host advances the game with
 *   Games.step, saves it and updates the widget, so the game moves one step per tap.
 *   Without [gameAction] the buttons do nothing.
 * - v3 tap actions: a box (or the widget) with tap runs [tapAction] for it; the host turns the
 *   action into a launch of its own activity (for a sheet) or of another app.
 * - An html node can't run on a home screen: it shows the picture in images["html"] (the host's
 *   snapshot of the page), else a muted box with the node's label.
 */
class DotSpecGlanceRenderer(
    private val context: Context,
    private val spec: DotSpec,
    device: DeviceSnapshot,
    /** What a tap on the widget does, for example actionStartActivity<MainActivity>(). */
    private val onClick: Action? = null,
    /** Pictures for image nodes, by src key. Missing keys show a muted placeholder. */
    private val images: Map<String, Bitmap> = emptyMap(),
    /** The game in progress for a game node; null or another game's state shows a new game. */
    private val game: GameState? = null,
    /** What a tap on a game button does, usually an ActionCallback that steps the game. */
    private val gameAction: ((GameMove) -> Action)? = null,
    /** What a v3 tap action does on this launcher, usually a launch of the host's own activity. */
    private val tapAction: ((TapAction) -> Action)? = null,
) {
    private val resolver = BindingResolver(spec, device)
    private val density = context.resources.displayMetrics.density

    /** The whole widget: theme background, corner radius and the layout tree. */
    @Composable
    fun Content(modifier: GlanceModifier = GlanceModifier.fillMaxSize()) {
        val size = LocalSize.current
        val radius = if (spec.theme.pill) minOf(size.width.value, size.height.value) / 2 else spec.theme.radius.toFloat()
        var m = modifier
            .background(color(spec.theme.bg))
            .cornerRadius(radius.dp)
            .appWidgetBackground()
        val widgetTap = spec.tap?.let { t -> tapAction?.invoke(t) }
        (widgetTap ?: onClick)?.let { m = m.clickable(it) }
        Box(
            modifier = m,
            contentAlignment = Alignment.TopStart,
        ) {
            NodeView(spec.root, GlanceModifier.fillMaxSize())
        }
    }

    @Composable
    private fun NodeView(node: Node, outer: GlanceModifier) {
        when (node) {
            is ColumnNode -> ColumnView(node, outer)
            is RowNode -> RowView(node, outer)
            is StackNode -> StackView(node, outer)
            is SpacerNode -> Spacer(outer.then(node.size?.let { GlanceModifier.size(it.dp) } ?: GlanceModifier))
            is TextNode -> TextView(node, outer)
            is IconNode -> IconView(node, outer)
            is ProgressNode -> ProgressView(node, outer)
            is ShapeNode -> ShapeView(node, outer)
            is ChartNode -> ChartView(node, outer)
            is GridNode -> GridView(node, outer)
            is DotMatrixNode -> DotMatrixView(node, outer)
            is ClockNode -> ClockView(node, outer)
            is GameNode -> GameView(node, outer)
            is ImageNode -> ImageView(node, outer)
            is HtmlNode -> HtmlView(node, outer)
        }
    }

    @Composable
    private fun HtmlView(node: HtmlNode, outer: GlanceModifier) {
        val widget = LocalSize.current
        val wide = node.fill || node.grow
        val w = if (wide) widget.width.value.toInt() else 160
        val h = node.height ?: if (wide) widget.height.value.toInt() else 120
        var m = outer
        m = if (wide) m.fillMaxWidth() else m.width(w.dp)
        m = if (node.height == null && wide) m.fillMaxHeight() else m.height(h.dp)
        val snap = images["html"]
        if (snap != null) {
            val bmp = Bitmaps.image(snap, w, h, io.github.ajeshab.dotspec.ImageFit.COVER, 0f, 0, null, density)
            Image(ImageProvider(bmp), contentDescription = node.label, modifier = m, contentScale = ContentScale.Crop)
        } else {
            Box(m.background(ColorProvider(Color(Bitmaps.withAlpha(argb(spec.theme.muted), 0.35f)))), contentAlignment = Alignment.Center) {
                Text(
                    text = node.label ?: "Open to play",
                    maxLines = 2,
                    style = TextStyle(color = color(spec.theme.fg), fontSize = 12.sp, textAlign = TextAlign.Center),
                )
            }
        }
    }

    // ---- containers ------------------------------------------------------------------------

    /**
     * Draws a column, row or stack box: fixed size, then the border as an outer box in the
     * border colour, then the gradient or background, corners and padding. [content] gets
     * the modifier for the Column, Row or Box itself.
     */
    @Composable
    private fun Container(node: ContainerNode, outer: GlanceModifier, content: @Composable (GlanceModifier) -> Unit) {
        val widget = LocalSize.current
        var m = outer
        node.width?.let { m = m.width(it.dp) }
        node.height?.let { m = m.height(it.dp) }
        node.tap?.let { t -> tapAction?.invoke(t) }?.let { m = m.clickable(it) }
        val w = node.width ?: widget.width.value.toInt()
        val h = node.height ?: widget.height.value.toInt()
        val radius = if (node.pill) minOf(w, h) / 2f else node.radius.toFloat()
        val border = node.border
        if (border == null) {
            content(paint(m, node, w, h, radius))
            return
        }
        val bw = node.borderWidth
        val fills = (node as Node).let { it === spec.root || it.fill || it.grow }
        var inner: GlanceModifier = GlanceModifier
        if (fills || node.width != null) inner = inner.fillMaxWidth()
        if (fills || node.height != null) inner = inner.fillMaxHeight()
        Box(m.background(color(border)).cornerRadius(radius.dp).padding(bw.dp)) {
            content(paint(inner, node, w - 2 * bw, h - 2 * bw, (radius - bw).coerceAtLeast(0f)))
        }
    }

    private fun paint(outer: GlanceModifier, node: ContainerNode, wDp: Int, hDp: Int, radius: Float): GlanceModifier {
        var m = outer
        val gradient = node.gradient
        val bg = node.bg
        if (gradient != null) {
            val colors = gradient.colors.map { argb(it) }.toIntArray()
            val bmp = Bitmaps.gradient(wDp.coerceAtLeast(1), hDp.coerceAtLeast(1), colors, gradient.angle, radius, density)
            m = m.background(ImageProvider(bmp), ContentScale.FillBounds)
        } else if (bg != null) {
            m = m.background(color(bg))
        }
        if (radius > 0f) m = m.cornerRadius(radius.dp)
        val i = node.insets
        if (i.top > 0 || i.end > 0 || i.bottom > 0 || i.start > 0) {
            m = m.padding(start = i.start.dp, top = i.top.dp, end = i.end.dp, bottom = i.bottom.dp)
        }
        return m
    }

    @Composable
    private fun ColumnView(node: ColumnNode, outer: GlanceModifier) = Container(node, outer) { m ->
        Column(
            modifier = m,
            horizontalAlignment = horizontal(node.align),
            verticalAlignment = vertical(node.arrange),
        ) {
            node.children.forEachIndexed { i, child ->
                if (i > 0 && node.gap > 0) Spacer(GlanceModifier.height(node.gap.dp))
                NodeView(child, columnChildModifier(child))
            }
        }
    }

    @Composable
    private fun RowView(node: RowNode, outer: GlanceModifier) = Container(node, outer) { m ->
        Row(
            modifier = m,
            horizontalAlignment = horizontal(node.arrange),
            verticalAlignment = vertical(node.align),
        ) {
            node.children.forEachIndexed { i, child ->
                if (i > 0 && node.gap > 0) Spacer(GlanceModifier.width(node.gap.dp))
                NodeView(child, rowChildModifier(child))
            }
        }
    }

    @Composable
    private fun StackView(node: StackNode, outer: GlanceModifier) = Container(node, outer) { m ->
        Box(
            modifier = m,
            contentAlignment = stackAlignment(node.align),
        ) {
            node.children.forEach { child ->
                NodeView(child, if (child.fill || child.grow) GlanceModifier.fillMaxSize() else GlanceModifier)
            }
        }
    }

    private fun Node.takesRemainingSpace() = grow || (this is SpacerNode && size == null)

    private fun ColumnScope.columnChildModifier(child: Node): GlanceModifier {
        var m: GlanceModifier = GlanceModifier
        if (child.takesRemainingSpace()) m = m.defaultWeight()
        if (child.fill) m = m.fillMaxWidth()
        return m
    }

    private fun RowScope.rowChildModifier(child: Node): GlanceModifier {
        var m: GlanceModifier = GlanceModifier
        if (child.takesRemainingSpace()) m = m.defaultWeight()
        if (child.fill) m = m.fillMaxHeight()
        return m
    }

    // ---- leaves ----------------------------------------------------------------------------

    @Composable
    private fun TextView(node: TextNode, outer: GlanceModifier) {
        val font = node.font ?: spec.theme.font
        val clock = ClockText.of(node.value, spec, resolver)
        if (clock != null) {
            AndroidRemoteViews(remoteViews = clockViews(node, font, clock), modifier = outer)
            return
        }
        Text(
            text = resolver.text(node.value),
            modifier = outer,
            maxLines = node.maxLines,
            style = TextStyle(
                color = color(node.color),
                fontSize = (node.size ?: node.style.sizeSp).sp,
                fontWeight = weight(weightOf(node)),
                textAlign = textAlign(node.align),
                fontFamily = family(font, weightOf(node)),
                textDecoration = if (node.strike) TextDecoration.LineThrough else null,
            ),
        )
    }

    private fun clockViews(node: TextNode, font: FontToken, clock: ClockText): RemoteViews {
        val layout = when (font) {
            FontToken.SERIF -> R.layout.dotspec_clock_serif
            FontToken.MONO -> R.layout.dotspec_clock_mono
            FontToken.CONDENSED -> R.layout.dotspec_clock_condensed
            else -> when {
                weightOf(node) <= 300 -> R.layout.dotspec_clock_sans_light
                weightOf(node) >= 600 -> R.layout.dotspec_clock_sans_bold
                weightOf(node) >= 500 -> R.layout.dotspec_clock_sans_medium
                else -> R.layout.dotspec_clock_sans
            }
        }
        return RemoteViews(context.packageName, layout).apply {
            val id = R.id.dotspec_clock
            // Same pattern for both modes: the spec, not the phone's 24-hour setting, picks the format.
            setCharSequence(id, "setFormat12Hour", clock.pattern)
            setCharSequence(id, "setFormat24Hour", clock.pattern)
            clock.timeZone?.let { setString(id, "setTimeZone", it) }
            setTextColor(id, Colors.argb(node.color, spec.theme).toInt())
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, (node.size ?: node.style.sizeSp).toFloat())
            if (node.strike) setInt(id, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG)
            setInt(id, "setMaxLines", node.maxLines)
            setInt(id, "setGravity", when (node.align) {
                Align.START -> Gravity.START or Gravity.CENTER_VERTICAL
                Align.CENTER -> Gravity.CENTER
                Align.END -> Gravity.END or Gravity.CENTER_VERTICAL
            })
        }
    }

    @Composable
    private fun IconView(node: IconNode, outer: GlanceModifier) {
        val res = IconResources.forName(resolver.icon(node.name)) ?: return
        Image(
            provider = ImageProvider(res),
            contentDescription = null,
            modifier = outer.size(node.size.dp),
            colorFilter = ColorFilter.tint(color(node.color)),
        )
    }

    @Composable
    private fun ProgressView(node: ProgressNode, outer: GlanceModifier) {
        val fraction = resolver.fraction(node.value)
        val wide = node.fill || node.grow
        when (node.kind) {
            ProgressKind.BAR -> if (node.segments > 1) {
                // Segments are boxes sharing the width, so they stay crisp at any size.
                val lit = Geometry.litSegments(node.segments, fraction)
                val gap = ((if (wide) LocalSize.current.width.value else node.size.toFloat()) * Geometry.segmentGap(node.segments))
                    .coerceAtLeast(1f)
                Row(outer.height(node.thickness.dp).let { if (wide) it.fillMaxWidth() else it.width(node.size.dp) }) {
                    for (i in 0 until node.segments) {
                        if (i > 0) Spacer(GlanceModifier.width(gap.dp))
                        Box(
                            GlanceModifier.defaultWeight().fillMaxHeight()
                                .background(color(if (i < lit) node.color else node.track))
                                .cornerRadius((node.thickness / 2f).dp),
                        ) {}
                    }
                }
            } else {
                LinearProgressIndicator(
                    progress = fraction,
                    modifier = outer.height(node.thickness.dp).let { if (wide) it else it.width(node.size.dp) },
                    color = color(node.color),
                    backgroundColor = color(node.track),
                )
            }
            ProgressKind.RING, ProgressKind.ARC -> Image(
                provider = ImageProvider(
                    Bitmaps.ring(
                        fraction, node.size, node.thickness,
                        argb(node.color), argb(node.track), density,
                        start = if (node.kind == ProgressKind.ARC) Geometry.ARC_START else -90f,
                        sweep = if (node.kind == ProgressKind.ARC) Geometry.ARC_SWEEP else 360f,
                        segments = node.segments,
                    ),
                ),
                contentDescription = "${(fraction * 100).toInt()}%",
                modifier = outer.size(node.size.dp),
            )
        }
    }

    @Composable
    private fun ShapeView(node: ShapeNode, outer: GlanceModifier) {
        when (node.shape) {
            ShapeKind.DOT -> Image(
                provider = ImageProvider(Bitmaps.dot(node.size, Colors.argb(node.color, spec.theme).toInt(), density)),
                contentDescription = null,
                modifier = outer.size(node.size.dp),
            )
            ShapeKind.LINE -> Box(
                modifier = outer
                    .let { if (node.width != null) it.width(node.width!!.dp) else it.fillMaxWidth() }
                    .height(node.size.dp)
                    .background(color(node.color))
                    .cornerRadius(node.radius.dp),
            ) {}
            ShapeKind.RECT -> Box(
                modifier = outer
                    .width((node.width ?: node.size).dp)
                    .height((node.height ?: node.size).dp)
                    .background(color(node.color))
                    .cornerRadius(node.radius.dp),
            ) {}
        }
    }

    // ---- v2 leaves -------------------------------------------------------------------------

    @Composable
    private fun ChartView(node: ChartNode, outer: GlanceModifier) {
        // Without a width the chart fills its row; draw it at the widget's width and let it scale.
        val width = node.width ?: (LocalSize.current.width.value.toInt() - 24).coerceAtLeast(16)
        val bmp = Bitmaps.chart(node, width, argb(node.color), argb(node.dim), node.track?.let { argb(it) }, density)
        Image(
            provider = ImageProvider(bmp),
            contentDescription = null,
            modifier = outer.let { m -> node.width?.let { m.width(it.dp) } ?: m.fillMaxWidth() }.height(node.height.dp),
            contentScale = ContentScale.FillBounds,
        )
    }

    @Composable
    private fun GridView(node: GridNode, outer: GlanceModifier) {
        val (w, h) = Geometry.gridSize(node)
        val bmp = Bitmaps.grid(node, Geometry.gridLevels(node, resolver), argb(node.color), argb(node.track), density)
        Image(ImageProvider(bmp), contentDescription = null, modifier = outer.width(w.dp).height(h.dp))
    }

    @Composable
    private fun GameView(node: GameNode, outer: GlanceModifier) {
        val state = game?.takeIf { Games.matches(it, node) } ?: Games.start(node)
        val (w, h) = Games.boardSize(node)
        val sprites = Games.palette(node).map { Bitmaps.withAlpha(argb(it.color), it.opacity.toFloat()) to it.shape }
        val bmp = Bitmaps.game(node, Games.paint(state, node), sprites, argb(node.track), density)
        val fg = color(spec.theme.fg)
        Column(modifier = outer, horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
            Image(ImageProvider(bmp), contentDescription = Games.status(state, node), modifier = GlanceModifier.width(w.dp).height(h.dp))
            if (node.controls) {
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.height(GAME_CONTROLS_DP.dp), verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Text(
                        text = Games.status(state, node),
                        maxLines = 1,
                        style = TextStyle(color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                    )
                    Games.moves(node).forEach { move ->
                        Spacer(GlanceModifier.width(4.dp))
                        var m = GlanceModifier.size(26.dp).background(color(node.track)).cornerRadius(6.dp)
                        gameAction?.let { m = m.clickable(it(move)) }
                        Box(modifier = m, contentAlignment = Alignment.Center) {
                            Text(
                                text = Games.glyph(move),
                                style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun DotMatrixView(node: DotMatrixNode, outer: GlanceModifier) {
        val clock = ClockText.of(node.value, spec, resolver)
        if (clock != null) {
            AndroidRemoteViews(remoteViews = dotMatrixClockViews(node, clock), modifier = outer)
            return
        }
        val text = resolver.text(node.value)
        val bmp = Bitmaps.dotMatrix(node, text, argb(node.color), node.off?.let { argb(it) }, density)
        Image(
            ImageProvider(bmp),
            contentDescription = text,
            modifier = outer.width((bmp.width / density).dp).height((bmp.height / density).dp),
        )
    }

    /**
     * A ticking dot-matrix clock. The text size makes Doto's digits as tall as the drawn
     * 7-row glyphs: 7 dots and 6 gaps, and Doto's digits are 0.7 of the text size.
     */
    private fun dotMatrixClockViews(node: DotMatrixNode, clock: ClockText): RemoteViews =
        RemoteViews(context.packageName, R.layout.dotspec_clock_dot).apply {
            val id = R.id.dotspec_clock
            setCharSequence(id, "setFormat12Hour", clock.pattern)
            setCharSequence(id, "setFormat24Hour", clock.pattern)
            clock.timeZone?.let { setString(id, "setTimeZone", it) }
            setTextColor(id, argb(node.color))
            val glyphDp = DotMatrixFont.ROWS * node.dot + (DotMatrixFont.ROWS - 1) * node.gap
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, glyphDp / DOTO_DIGIT_HEIGHT)
        }

    @Composable
    private fun ClockView(node: ClockNode, outer: GlanceModifier) {
        val face = node.face?.let { argb(it) }
        val tick = argb(node.tickColor)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val zone = (node.zone?.let { spec.data[it] } as? ClockSource)?.tz
            val views = RemoteViews(context.packageName, R.layout.dotspec_analog_clock).apply {
                val id = R.id.dotspec_analog
                setIcon(id, "setDial", Icon.createWithBitmap(Bitmaps.clockDial(node, face, tick, density)))
                setIcon(id, "setHourHand", Icon.createWithBitmap(
                    Bitmaps.clockHand(node.size, 0f, 0.5f, 0.05f, argb(node.hands), false, density)))
                setIcon(id, "setMinuteHand", Icon.createWithBitmap(
                    Bitmaps.clockHand(node.size, 0f, 0.75f, 0.035f, argb(node.accent), true, density)))
                zone?.let { setString(id, "setTimeZone", it) }
            }
            AndroidRemoteViews(remoteViews = views, modifier = outer.size(node.size.dp))
        } else {
            val (hour, minute) = resolver.hourMinute(node.zone)
            val bmp = Bitmaps.clock(node, hour, minute, face, tick, argb(node.hands), argb(node.accent), density)
            Image(ImageProvider(bmp), contentDescription = null, modifier = outer.size(node.size.dp))
        }
    }

    @Composable
    private fun ImageView(node: ImageNode, outer: GlanceModifier) {
        val widget = LocalSize.current
        val wide = node.width == null && (node.fill || node.grow)
        val tall = node.height == null && (node.fill || node.grow)
        val w = node.width ?: if (wide) widget.width.value.toInt() else 48
        val h = node.height ?: if (tall) widget.height.value.toInt() else 48
        var m = outer
        m = if (wide) m.fillMaxWidth() else m.width(w.dp)
        m = if (tall) m.fillMaxHeight() else m.height(h.dp)
        val radius = if (node.pill) minOf(w, h) / 2f else node.radius.toFloat()
        if (radius > 0f) m = m.cornerRadius(radius.dp)
        val src = images[node.src]
        if (src != null) {
            val bmp = Bitmaps.image(src, w, h, node.fit, radius, node.blur, node.scrim?.let { argb(it) }, density)
            Image(ImageProvider(bmp), contentDescription = null, modifier = m, contentScale = ContentScale.Crop)
        } else {
            Box(m.background(ColorProvider(Color(Bitmaps.withAlpha(argb(spec.theme.muted), 0.35f))))) {
                node.scrim?.let { Box(GlanceModifier.fillMaxSize().background(color(it))) {} }
            }
        }
    }

    // ---- tokens ----------------------------------------------------------------------------

    private fun argb(token: String): Int = Colors.argb(token, spec.theme).toInt()

    private fun color(token: String): ColorProvider = ColorProvider(Color(argb(token)))

    private fun horizontal(a: Align) = when (a) {
        Align.START -> Alignment.Horizontal.Start
        Align.CENTER -> Alignment.Horizontal.CenterHorizontally
        Align.END -> Alignment.Horizontal.End
    }

    private fun vertical(a: Align) = when (a) {
        Align.START -> Alignment.Vertical.Top
        Align.CENTER -> Alignment.Vertical.CenterVertically
        Align.END -> Alignment.Vertical.Bottom
    }

    private fun stackAlignment(a: StackAlign) = Alignment(horizontal(a.horizontal), vertical(a.vertical))

    private fun textAlign(a: Align) = when (a) {
        Align.START -> TextAlign.Start
        Align.CENTER -> TextAlign.Center
        Align.END -> TextAlign.End
    }

    /** The text's weight: the v2 weight if set, else its style's. */
    private fun weightOf(node: TextNode): Int = node.weight?.value ?: node.style.weight

    private fun weight(w: Int) = when {
        w >= 600 -> FontWeight.Bold
        w >= 500 -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    /** Malayalam, Devanagari and Tamil use the system Noto fonts through the default family. */
    private fun family(font: FontToken, weight: Int) = when (font) {
        FontToken.SERIF -> FontFamily.Serif
        FontToken.MONO -> FontFamily.Monospace
        FontToken.CONDENSED -> FontFamily("sans-serif-condensed")
        FontToken.SANS -> when {
            weight <= 100 -> FontFamily("sans-serif-thin")
            weight <= 300 -> FontFamily("sans-serif-light")
            weight >= 900 -> FontFamily("sans-serif-black")
            else -> FontFamily.SansSerif
        }
        else -> FontFamily.SansSerif
    }
}

/** Height of Doto's digits as a share of its text size (measured from the font). */
private const val DOTO_DIGIT_HEIGHT = 0.7f
private const val GAME_CONTROLS_DP = 28
