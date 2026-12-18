package io.github.ajeshab.dotspec.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ajeshab.dotspec.Align
import io.github.ajeshab.dotspec.BindingResolver
import io.github.ajeshab.dotspec.Colors
import io.github.ajeshab.dotspec.ColumnNode
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.FontToken
import io.github.ajeshab.dotspec.IconNode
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
import io.github.ajeshab.dotspec.TextStyleToken

/**
 * In-app preview of a DotSpec with Compose Multiplatform, for galleries, editors and feeds
 * on Android, iOS and desktop. It follows the same layout rules as the home-screen renderers
 * (Glance on Android, SwiftUI on iOS), so what you see in the app is what lands on the
 * home screen. Clock text is drawn as the current time; callers recompose with a fresh
 * [device] snapshot to tick it.
 *
 * [cellDp] is the size of one home-screen cell: small is 2x2 cells, medium 4x2, large 4x4.
 */
@Composable
fun DotSpecPreview(spec: DotSpec, device: DeviceSnapshot, modifier: Modifier = Modifier, cellDp: Int = 76) {
    val resolver = remember(spec, device) { BindingResolver(spec, device) }
    val scope = PreviewScope(spec, resolver)
    Box(
        modifier = modifier
            .size((spec.size.columns * cellDp).dp, (spec.size.rows * cellDp).dp)
            .clip(RoundedCornerShape(spec.theme.radius.dp))
            .background(scope.color(spec.theme.bg)),
    ) {
        scope.NodeView(spec.root, Modifier.fillMaxSize())
    }
}

private class PreviewScope(val spec: DotSpec, val resolver: BindingResolver) {

    fun color(token: String) = Color(Colors.argb(token, spec.theme).toInt())

    @Composable
    fun NodeView(node: Node, outer: Modifier) {
        when (node) {
            is ColumnNode -> Column(
                modifier = container(outer, node.padding, node.bg, node.radius),
                verticalArrangement = arrangementV(node.arrange, node.gap),
                horizontalAlignment = horizontal(node.align),
            ) { node.children.forEach { NodeView(it, childOf(it)) } }

            is RowNode -> Row(
                modifier = container(outer, node.padding, node.bg, node.radius),
                horizontalArrangement = arrangementH(node.arrange, node.gap),
                verticalAlignment = vertical(node.align),
            ) { node.children.forEach { NodeView(it, childOf(it)) } }

            is StackNode -> Box(
                modifier = container(outer, node.padding, node.bg, node.radius),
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
        }
    }

    private fun container(outer: Modifier, padding: Int, bg: String?, radius: Int): Modifier {
        var m = outer
        if (radius > 0) m = m.clip(RoundedCornerShape(radius.dp))
        if (bg != null) m = m.background(color(bg))
        if (padding > 0) m = m.padding(padding.dp)
        return m
    }

    private fun Node.takesRemainingSpace() = grow || (this is SpacerNode && size == null)

    private fun ColumnScope.childOf(child: Node): Modifier {
        var m: Modifier = Modifier
        if (child.takesRemainingSpace()) m = m.weight(1f)
        if (child.fill) m = m.fillMaxWidth()
        return m
    }

    private fun RowScope.childOf(child: Node): Modifier {
        var m: Modifier = Modifier
        if (child.takesRemainingSpace()) m = m.weight(1f)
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
                fontSize = node.style.sizeSp.sp,
                fontWeight = weight(node.style),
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
        when (node.kind) {
            ProgressKind.BAR -> {
                val shape = RoundedCornerShape(50)
                val sized = outer.height(node.thickness.dp).let { if (node.fill || node.grow) it else it.width(node.size.dp) }
                Box(sized.clip(shape).background(track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(shape).background(fg))
                }
            }
            ProgressKind.RING -> Canvas(outer.size(node.size.dp)) {
                val stroke = node.thickness.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (fraction > 0f) {
                    drawArc(fg, -90f, 360f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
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
