package io.github.ajeshab.dotspec.glance

import android.content.Context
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
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ajeshab.dotspec.Align
import io.github.ajeshab.dotspec.BindingResolver
import io.github.ajeshab.dotspec.ClockText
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
 * Draws a validated [DotSpec] as Glance composables inside an app widget.
 * Validate specs with [io.github.ajeshab.dotspec.DotSpecValidator] before you render them.
 *
 * Mapping notes:
 * - column/row/stack map to Column/Row/Box; gap becomes Spacers between children.
 * - grow (and spacers without size) use defaultWeight() in the parent's scope.
 * - Text with a clock binding is a real TextClock (via AndroidRemoteViews), so the time
 *   ticks every minute without spending the widget's refresh budget.
 * - Rings and dots are bitmaps; bars are LinearProgressIndicator.
 * - cornerRadius only clips on Android 12+; older launchers show square corners.
 */
class DotSpecGlanceRenderer(
    private val context: Context,
    private val spec: DotSpec,
    device: DeviceSnapshot,
    /** What a tap on the widget does, for example actionStartActivity<MainActivity>(). */
    private val onClick: Action? = null,
) {
    private val resolver = BindingResolver(spec, device)
    private val density = context.resources.displayMetrics.density

    /** The whole widget: theme background, corner radius and the layout tree. */
    @Composable
    fun Content(modifier: GlanceModifier = GlanceModifier.fillMaxSize()) {
        var m = modifier
            .background(color(spec.theme.bg))
            .cornerRadius(spec.theme.radius.dp)
            .appWidgetBackground()
        onClick?.let { m = m.clickable(it) }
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
        }
    }

    // ---- containers ------------------------------------------------------------------------

    private fun containerModifier(outer: GlanceModifier, padding: Int, bg: String?, radius: Int): GlanceModifier {
        var m = outer
        if (bg != null) m = m.background(color(bg))
        if (radius > 0) m = m.cornerRadius(radius.dp)
        if (padding > 0) m = m.padding(padding.dp)
        return m
    }

    @Composable
    private fun ColumnView(node: ColumnNode, outer: GlanceModifier) {
        Column(
            modifier = containerModifier(outer, node.padding, node.bg, node.radius),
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
    private fun RowView(node: RowNode, outer: GlanceModifier) {
        Row(
            modifier = containerModifier(outer, node.padding, node.bg, node.radius),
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
    private fun StackView(node: StackNode, outer: GlanceModifier) {
        Box(
            modifier = containerModifier(outer, node.padding, node.bg, node.radius),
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
                fontSize = node.style.sizeSp.sp,
                fontWeight = weight(node.style),
                textAlign = textAlign(node.align),
                fontFamily = family(font, node.style),
            ),
        )
    }

    private fun clockViews(node: TextNode, font: FontToken, clock: ClockText): RemoteViews {
        val layout = when (font) {
            FontToken.SERIF -> R.layout.dotspec_clock_serif
            FontToken.MONO -> R.layout.dotspec_clock_mono
            FontToken.CONDENSED -> R.layout.dotspec_clock_condensed
            else -> when {
                node.style.weight <= 300 -> R.layout.dotspec_clock_sans_light
                node.style.weight >= 600 -> R.layout.dotspec_clock_sans_bold
                node.style.weight >= 500 -> R.layout.dotspec_clock_sans_medium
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
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, node.style.sizeSp.toFloat())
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
        when (node.kind) {
            ProgressKind.BAR -> LinearProgressIndicator(
                progress = fraction,
                modifier = outer.height(node.thickness.dp).let { if (node.fill || node.grow) it else it.width(node.size.dp) },
                color = color(node.color),
                backgroundColor = color(node.track),
            )
            ProgressKind.RING -> Image(
                provider = ImageProvider(
                    Bitmaps.ring(
                        fraction, node.size, node.thickness,
                        Colors.argb(node.color, spec.theme).toInt(),
                        Colors.argb(node.track, spec.theme).toInt(),
                        density,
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

    // ---- tokens ----------------------------------------------------------------------------

    private fun color(token: String): ColorProvider = ColorProvider(Color(Colors.argb(token, spec.theme).toInt()))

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

    private fun weight(s: TextStyleToken) = when {
        s.weight >= 600 -> FontWeight.Bold
        s.weight >= 500 -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    /** Malayalam, Devanagari and Tamil use the system Noto fonts through the default family. */
    private fun family(font: FontToken, style: TextStyleToken) = when (font) {
        FontToken.SERIF -> FontFamily.Serif
        FontToken.MONO -> FontFamily.Monospace
        FontToken.CONDENSED -> FontFamily("sans-serif-condensed")
        FontToken.SANS -> if (style.weight <= 300) FontFamily("sans-serif-light") else FontFamily.SansSerif
        else -> FontFamily.SansSerif
    }
}
