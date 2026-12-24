package io.github.ajeshab.dotwidget.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ajeshab.dotwidget.Align
import io.github.ajeshab.dotwidget.BindingResolver
import io.github.ajeshab.dotwidget.CellShape
import io.github.ajeshab.dotwidget.ChartKind
import io.github.ajeshab.dotwidget.ChartNode
import io.github.ajeshab.dotwidget.ClockNode
import io.github.ajeshab.dotwidget.Colors
import io.github.ajeshab.dotwidget.ColumnNode
import io.github.ajeshab.dotwidget.ContainerNode
import io.github.ajeshab.dotwidget.DeviceSnapshot
import io.github.ajeshab.dotwidget.DotMatrixFont
import io.github.ajeshab.dotwidget.DotMatrixNode
import io.github.ajeshab.dotwidget.DotWidgetSpec
import io.github.ajeshab.dotwidget.FontToken
import io.github.ajeshab.dotwidget.TapAction
import io.github.ajeshab.dotwidget.Geometry
import io.github.ajeshab.dotwidget.GridNode
import io.github.ajeshab.dotwidget.IconNode
import io.github.ajeshab.dotwidget.ImageFit
import io.github.ajeshab.dotwidget.ImageNode
import io.github.ajeshab.dotwidget.Node
import io.github.ajeshab.dotwidget.ProgressKind
import io.github.ajeshab.dotwidget.ProgressNode
import io.github.ajeshab.dotwidget.RowNode
import io.github.ajeshab.dotwidget.ShapeKind
import io.github.ajeshab.dotwidget.ShapeNode
import io.github.ajeshab.dotwidget.SpacerNode
import io.github.ajeshab.dotwidget.StackAlign
import io.github.ajeshab.dotwidget.StackNode
import io.github.ajeshab.dotwidget.TextNode
import io.github.ajeshab.dotwidget.TextStyleToken
import io.github.ajeshab.dotwidget.TickKind
import io.github.ajeshab.dotwidget.insets

/**
 * In-app preview of a DotWidget with Compose Multiplatform, for galleries, editors and feeds
 * on Android, iOS and desktop. It follows the same layout rules as the home-screen renderers
 * (Glance on Android, SwiftUI on iOS), so what you see in the app is what lands on the
 * home screen. Clock text is drawn as the current time; callers recompose with a fresh
 * [device] snapshot to tick it.
 *
 * [cellDp] is the size of one home-screen cell: small is 2x2 cells, medium 4x2, large 4x4.
 * [images] supplies the picture for each image node's src key; return null to show the
 * muted placeholder (DotWidget never loads pictures from the network itself).
 *
 * With [interactive] set, [onTap] receives the tap action of a tapped box (or of the widget);
 * the host runs JavaScript actions, opens sheets or other apps. JsWidgetPreview does that for
 * JavaScript widgets.
 */
@Composable
fun DotWidgetPreview(
    spec: DotWidgetSpec,
    device: DeviceSnapshot,
    modifier: Modifier = Modifier,
    cellDp: Int = 76,
    images: (String) -> ImageBitmap? = { null },
    interactive: Boolean = false,
    onTap: ((TapAction) -> Unit)? = null,
) {
    val resolver = remember(spec, device) { BindingResolver(spec, device) }
    val scope = PreviewScope(spec, resolver, images, interactive, onTap)
    val shape = if (spec.theme.pill) RoundedCornerShape(50) else RoundedCornerShape(spec.theme.radius.dp)
    var box = modifier
        .size((spec.size.columns * cellDp).dp, (spec.size.rows * cellDp).dp)
        .clip(shape)
        .background(scope.color(spec.theme.bg))
    val widgetTap = spec.tap
    if (interactive && onTap != null && widgetTap != null) box = box.clickable { onTap(widgetTap) }
    Box(
        modifier = box,
    ) {
        scope.NodeView(spec.root, Modifier.fillMaxSize())
    }
}

private class PreviewScope(
    val spec: DotWidgetSpec,
    val resolver: BindingResolver,
    val images: (String) -> ImageBitmap?,
    val interactive: Boolean = false,
    val onTap: ((TapAction) -> Unit)? = null,
) {

    fun color(token: String) = Color(Colors.argb(token, spec.theme).toInt())

    @Composable
    fun NodeView(node: Node, outer: Modifier) {
        when (node) {
            is ColumnNode -> Column(
                modifier = container(outer, node),
                verticalArrangement = arrangementV(node.arrange, node.gap),
                horizontalAlignment = horizontal(node.align),
            ) { node.children.forEach { NodeView(it, childOf(it, node.children)) } }

            is RowNode -> Row(
                modifier = container(outer, node),
                horizontalArrangement = arrangementH(node.arrange, node.gap),
                verticalAlignment = vertical(node.align),
            ) { node.children.forEach { NodeView(it, childOf(it, node.children)) } }

            is StackNode -> Box(
                modifier = container(outer, node),
                contentAlignment = stack(node.align),
            ) { node.children.forEach { NodeView(it, childOf(it)) } }

            is SpacerNode -> Spacer(outer.then(node.size?.let { Modifier.size(it.dp) } ?: Modifier))
            is TextNode -> TextView(node, outer)
            is IconNode -> {
                val vector = Icons.vector(resolver.icon(node.name)) ?: return
                Image(vector, null, outer.size(node.size.dp), colorFilter = ColorFilter.tint(color(node.color)))
            }
            is ProgressNode -> ProgressView(node, outer)
            is ShapeNode -> ShapeView(node, outer)
            is ChartNode -> ChartView(node, outer)
            is GridNode -> GridView(node, outer)
            is DotMatrixNode -> DotMatrixView(node, outer)
            is ClockNode -> ClockView(node, outer)
            is ImageNode -> ImageView(node, outer)
        }
    }

    private fun container(outer: Modifier, node: ContainerNode): Modifier {
        var m = outer
        val tap = node.tap
        val handler = onTap
        if (interactive && handler != null && tap != null) m = m.clickable { handler(tap) }
        node.width?.let { m = m.width(it.dp) }
        node.height?.let { m = m.height(it.dp) }
        val shape: Shape? = when {
            node.pill -> RoundedCornerShape(50)
            node.radius > 0 -> RoundedCornerShape(node.radius.dp)
            else -> null
        }
        if (shape != null) m = m.clip(shape)
        val gradient = node.gradient
        val bg = node.bg
        if (gradient != null) {
            val colors = gradient.colors.map { color(it) }
            m = m.drawBehind {
                val (a, b) = Geometry.gradientLine(gradient.angle, size.width, size.height)
                drawRect(Brush.linearGradient(colors, Offset(a.x, a.y), Offset(b.x, b.y)))
            }
        } else if (bg != null) {
            m = m.background(color(bg))
        }
        node.border?.let { m = m.border(node.borderWidth.dp, color(it), shape ?: RectangleShape) }
        val i = node.insets
        if (i.top > 0 || i.end > 0 || i.bottom > 0 || i.start > 0) {
            m = m.padding(start = i.start.dp, top = i.top.dp, end = i.end.dp, bottom = i.bottom.dp)
        }
        return m
    }

    private fun Node.takesRemainingSpace() = grow || (this is SpacerNode && size == null)

    /**
     * A grid sized by its cells can be taller or wider than the space its siblings leave it. It is
     * measured last (weight without fill) so the siblings keep their size, and it shrinks to fit;
     * not when a sibling takes the remaining space, which would split that space between them.
     */
    private fun Node.shrinksToFit(siblings: List<Node>) =
        this is GridNode && !takesRemainingSpace() && siblings.none { it.takesRemainingSpace() }

    private fun ColumnScope.childOf(child: Node, siblings: List<Node>): Modifier {
        var m: Modifier = Modifier
        if (child.takesRemainingSpace()) m = m.weight(1f)
        else if (child.shrinksToFit(siblings)) m = m.weight(1f, fill = false)
        if (child.fill) m = m.fillMaxWidth()
        return m
    }

    private fun RowScope.childOf(child: Node, siblings: List<Node>): Modifier {
        var m: Modifier = Modifier
        if (child.takesRemainingSpace()) m = m.weight(1f)
        else if (child.shrinksToFit(siblings)) m = m.weight(1f, fill = false)
        if (child.fill) m = m.fillMaxHeight()
        return m
    }

    @Suppress("UnusedReceiverParameter")
    private fun BoxScope.childOf(child: Node): Modifier =
        if (child.fill || child.grow) Modifier.fillMaxSize() else Modifier

    @Composable
    private fun TextView(node: TextNode, outer: Modifier) {
        val font = node.font ?: spec.theme.font
        BasicText(
            text = resolver.text(node.value),
            modifier = outer,
            maxLines = node.maxLines,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = color(node.color),
                fontSize = (node.size ?: node.style.sizeSp).sp,
                fontWeight = node.weight?.let { FontWeight(it.value) } ?: weight(node.style),
                textDecoration = if (node.strike) TextDecoration.LineThrough else null,
                fontFamily = family(font),
                textAlign = when (node.align) {
                    Align.START -> TextAlign.Start
                    Align.CENTER -> TextAlign.Center
                    Align.END -> TextAlign.End
                },
            ),
        )
    }

    @Composable
    private fun ProgressView(node: ProgressNode, outer: Modifier) {
        val fraction = resolver.fraction(node.value)
        val fg = color(node.color)
        val track = color(node.track)
        val segmented = node.segments > 1
        when (node.kind) {
            ProgressKind.BAR -> {
                val shape = RoundedCornerShape(50)
                val sized = outer.height(node.thickness.dp).let { if (node.fill || node.grow) it else it.width(node.size.dp) }
                if (segmented) {
                    val lit = Geometry.litSegments(node.segments, fraction)
                    val segs = Geometry.segments(node.segments, Geometry.segmentGap(node.segments))
                    Canvas(sized) {
                        val r = CornerRadius(size.height / 2, size.height / 2)
                        segs.forEachIndexed { i, (start, length) ->
                            drawRoundRect(
                                if (i < lit) fg else track,
                                topLeft = Offset(start * size.width, 0f),
                                size = Size(length * size.width, size.height),
                                cornerRadius = r,
                            )
                        }
                    }
                } else {
                    Box(sized.clip(shape).background(track)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(shape).background(fg))
                    }
                }
            }
            ProgressKind.RING, ProgressKind.ARC -> Canvas(outer.size(node.size.dp)) {
                // A ring starts at 12 o'clock; an arc sweeps 270 degrees with the gap at the bottom.
                val start = if (node.kind == ProgressKind.ARC) Geometry.ARC_START else -90f
                val sweep = if (node.kind == ProgressKind.ARC) Geometry.ARC_SWEEP else 360f
                val stroke = node.thickness.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(inset, inset)
                if (segmented) {
                    val lit = Geometry.litSegments(node.segments, fraction)
                    Geometry.segments(node.segments, Geometry.segmentGap(node.segments)).forEachIndexed { i, (s0, len) ->
                        drawArc(
                            if (i < lit) fg else track, start + sweep * s0, sweep * len, false, topLeft, arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Butt),
                        )
                    }
                } else {
                    drawArc(track, start, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    if (fraction > 0f) {
                        drawArc(fg, start, sweep * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
            }
        }
    }

    @Composable
    private fun ShapeView(node: ShapeNode, outer: Modifier) {
        val c = color(node.color)
        when (node.shape) {
            ShapeKind.DOT -> Box(outer.size(node.size.dp).clip(CircleShape).background(c))
            ShapeKind.LINE -> Box(
                outer.let { m -> node.width?.let { m.width(it.dp) } ?: m.fillMaxWidth() }
                    .height(node.size.dp).clip(RoundedCornerShape(node.radius.dp)).background(c),
            )
            ShapeKind.RECT -> Box(
                outer.width((node.width ?: node.size).dp).height((node.height ?: node.size).dp)
                    .clip(RoundedCornerShape(node.radius.dp)).background(c),
            )
        }
    }

    @Composable
    private fun ChartView(node: ChartNode, outer: Modifier) {
        val sized = outer.then(node.width?.let { Modifier.width(it.dp) } ?: Modifier.fillMaxWidth()).height(node.height.dp)
        val main = color(node.color)
        val dim = color(node.dim)
        val track = node.track?.let { color(it) }
        Canvas(sized) {
            val w = size.width
            val h = size.height
            val gap = node.gap.dp.toPx()
            val radius = node.radius.dp.toPx()
            when (node.kind) {
                ChartKind.BAR -> {
                    if (track != null) {
                        Geometry.barSlots(node.values.size, w, h, gap).forEach { r ->
                            val c = minOf(radius, r.w / 2)
                            drawRoundRect(track, Offset(r.x, r.y), Size(r.w, r.h), CornerRadius(c, c))
                        }
                    }
                    Geometry.bars(node.values, node.max, w, h, gap).forEachIndexed { i, r ->
                        if (r.h <= 0f) return@forEachIndexed
                        val hi = node.highlight
                        val c = minOf(radius, r.w / 2, r.h / 2)
                        drawRoundRect(if (hi == null || hi == i) main else dim, Offset(r.x, r.y), Size(r.w, r.h), CornerRadius(c, c))
                    }
                }
                ChartKind.LINE, ChartKind.AREA -> {
                    val t = node.thickness.dp.toPx()
                    val pts = Geometry.linePoints(node.values, node.max, w, h, t / 2)
                    if (pts.isEmpty()) return@Canvas
                    val line = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    if (node.kind == ChartKind.AREA) {
                        val area = Path().apply {
                            addPath(line)
                            lineTo(pts.last().x, h)
                            lineTo(pts.first().x, h)
                            close()
                        }
                        drawPath(area, main.copy(alpha = main.alpha * 0.25f))
                    }
                    drawPath(line, main, style = Stroke(t, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    node.highlight?.let { hi -> pts.getOrNull(hi)?.let { drawCircle(main, t * 2, Offset(it.x, it.y)) } }
                }
            }
        }
    }

    @Composable
    private fun GridView(node: GridNode, outer: Modifier) {
        val levels = Geometry.gridLevels(node, resolver)
        val (w, h) = Geometry.gridSize(node)
        val main = color(node.color)
        val track = color(node.track)
        val palette = node.colors?.map { color(it) }
        val indices = Geometry.gridColors(node)
        Canvas(outer.shrinkToFit(w.coerceAtLeast(1), h.coerceAtLeast(1))) {
            // 1 at full size, less when the grid was shrunk to fit.
            val scale = size.width / w.coerceAtLeast(1).dp.toPx()
            val cell = node.cell.dp.toPx() * scale
            val step = (node.cell + node.gap).dp.toPx() * scale
            for (r in 0 until node.rows) for (c in 0 until node.cols) {
                val i = r * node.cols + c
                val level = levels[i]
                val fill = when {
                    palette != null && indices != null -> if (indices[i] > 0) palette[indices[i] - 1] else track
                    level > 0f -> main.copy(alpha = main.alpha * Geometry.cellAlpha(level))
                    else -> track
                }
                cellAt(node.shape, fill, Offset(c * step, r * step), cell, cell / 4)
            }
        }
    }

    @Composable
    private fun DotMatrixView(node: DotMatrixNode, outer: Modifier) {
        val layout = DotMatrixFont.layout(resolver.text(node.value))
        val (w, h) = DotMatrixFont.sizeDp(layout.cols, node.dot, node.gap)
        val on = color(node.color)
        val off = node.off?.let { color(it) }
        Canvas(outer.size(w.coerceAtLeast(1).dp, h.dp)) {
            val dot = node.dot.dp.toPx()
            val step = (node.dot + node.gap).dp.toPx()
            for (r in 0 until layout.rows) for (c in 0 until layout.cols) {
                val lit = layout.lit[r][c]
                val fill = if (lit) on else off ?: continue
                cellAt(node.shape, fill, Offset(c * step, r * step), dot, 0f)
            }
        }
    }

    /** [w] x [h] dp, scaled down evenly when the constraints are smaller. */
    private fun Modifier.shrinkToFit(w: Int, h: Int): Modifier = layout { measurable, constraints ->
        val fullW = w.dp.roundToPx()
        val fullH = h.dp.roundToPx()
        var scale = 1f
        if (constraints.hasBoundedWidth) scale = minOf(scale, constraints.maxWidth.toFloat() / fullW)
        if (constraints.hasBoundedHeight) scale = minOf(scale, constraints.maxHeight.toFloat() / fullH)
        val pw = (fullW * scale).toInt().coerceAtLeast(1)
        val ph = (fullH * scale).toInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(pw, ph))
        layout(pw, ph) { placeable.place(0, 0) }
    }

    private fun DrawScope.cellAt(shape: CellShape, fill: Color, topLeft: Offset, side: Float, corner: Float) {
        when (shape) {
            CellShape.DOT -> drawCircle(fill, side / 2, Offset(topLeft.x + side / 2, topLeft.y + side / 2))
            CellShape.SQUARE -> drawRoundRect(fill, topLeft, Size(side, side), CornerRadius(corner, corner))
        }
    }

    @Composable
    private fun ClockView(node: ClockNode, outer: Modifier) {
        val (hour, minute) = resolver.hourMinute(node.zone)
        val (hourDeg, minuteDeg) = Geometry.handAngles(hour, minute)
        val face = node.face?.let { color(it) }
        val hands = color(node.hands)
        val accent = color(node.accent)
        val tick = color(node.tickColor)
        Canvas(outer.size(node.size.dp)) {
            val s = size.minDimension
            val c = s / 2
            if (face != null) drawCircle(face, c, Offset(c, c))
            val count = when (node.ticks) {
                TickKind.NONE -> 0
                TickKind.HOURS -> 12
                TickKind.MINUTES -> 60
            }
            for (i in 0 until count) {
                val major = node.ticks == TickKind.HOURS || i % 5 == 0
                val len = s * if (major) 0.08f else 0.04f
                val deg = i * 360f / count
                val a = Geometry.onCircle(c, c, c - s * 0.06f, deg)
                val b = Geometry.onCircle(c, c, c - s * 0.06f - len, deg)
                drawLine(tick, Offset(a.x, a.y), Offset(b.x, b.y), maxOf(1f, s * if (major) 0.025f else 0.012f), StrokeCap.Round)
            }
            fun hand(deg: Float, length: Float, width: Float, fill: Color) {
                val p = Geometry.onCircle(c, c, length, deg)
                drawLine(fill, Offset(c, c), Offset(p.x, p.y), width, StrokeCap.Round)
            }
            hand(hourDeg, c * 0.5f, s * 0.05f, hands)
            hand(minuteDeg, c * 0.75f, s * 0.035f, accent)
            drawCircle(accent, s * 0.04f, Offset(c, c))
        }
    }

    @Composable
    private fun ImageView(node: ImageNode, outer: Modifier) {
        val wide = node.width == null && (node.fill || node.grow)
        val tall = node.height == null && (node.fill || node.grow)
        var m = outer
        m = node.width?.let { m.width(it.dp) } ?: if (wide) m.fillMaxWidth() else m.width(48.dp)
        m = node.height?.let { m.height(it.dp) } ?: if (tall) m.fillMaxHeight() else m.height(48.dp)
        val shape = if (node.pill) RoundedCornerShape(50) else RoundedCornerShape(node.radius.dp)
        val bitmap = images(node.src)
        Box(m.clip(shape)) {
            if (bitmap != null) {
                Image(
                    bitmap, null,
                    Modifier.fillMaxSize().let { if (node.blur > 0) it.blur((node.blur / 2f).dp) else it },
                    contentScale = if (node.fit == ImageFit.COVER) ContentScale.Crop else ContentScale.Fit,
                )
            } else {
                val muted = color(spec.theme.muted)
                Box(Modifier.fillMaxSize().background(muted.copy(alpha = muted.alpha * 0.35f)))
            }
            node.scrim?.let { Box(Modifier.fillMaxSize().background(color(it))) }
        }
    }

    private fun horizontal(a: Align) = when (a) {
        Align.START -> Alignment.Start
        Align.CENTER -> Alignment.CenterHorizontally
        Align.END -> Alignment.End
    }

    private fun vertical(a: Align) = when (a) {
        Align.START -> Alignment.Top
        Align.CENTER -> Alignment.CenterVertically
        Align.END -> Alignment.Bottom
    }

    private fun arrangementV(a: Align, gap: Int) = Arrangement.spacedBy(gap.dp, vertical(a))
    private fun arrangementH(a: Align, gap: Int) = Arrangement.spacedBy(gap.dp, horizontal(a))

    private fun stack(a: StackAlign): Alignment = when (a) {
        StackAlign.TOP_START -> Alignment.TopStart
        StackAlign.TOP -> Alignment.TopCenter
        StackAlign.TOP_END -> Alignment.TopEnd
        StackAlign.START -> Alignment.CenterStart
        StackAlign.CENTER -> Alignment.Center
        StackAlign.END -> Alignment.CenterEnd
        StackAlign.BOTTOM_START -> Alignment.BottomStart
        StackAlign.BOTTOM -> Alignment.BottomCenter
        StackAlign.BOTTOM_END -> Alignment.BottomEnd
    }

    private fun weight(s: TextStyleToken) = when {
        s.weight <= 300 -> FontWeight.Light
        s.weight >= 600 -> FontWeight.Bold
        s.weight >= 500 -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    private fun family(font: FontToken) = when (font) {
        FontToken.SERIF -> FontFamily.Serif
        FontToken.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
}

private const val GAME_CONTROLS_DP = 28
