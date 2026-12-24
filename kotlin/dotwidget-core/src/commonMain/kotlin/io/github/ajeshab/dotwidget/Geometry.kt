package io.github.ajeshab.dotwidget

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared drawing maths for the v2 nodes, so Compose, Glance (bitmaps) and SwiftUI place
 * every bar, point, cell and hand the same way. Sizes are in the caller's units (dp or px).
 */
object Geometry {
    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float)
    data class Point(val x: Float, val y: Float)

    /** The scale top: max if given and positive, else the largest value (at least a tiny bit above 0). */
    fun chartTop(values: List<Double>, max: Double?): Double {
        val top = max?.takeIf { it > 0 } ?: values.maxOrNull() ?: 1.0
        return if (top <= 0.0) 1.0 else top
    }

    /** One bar per value, growing up from the bottom of a [width] x [height] box. */
    fun bars(values: List<Double>, max: Double?, width: Float, height: Float, gap: Float): List<Rect> {
        if (values.isEmpty()) return emptyList()
        val top = chartTop(values, max)
        val n = values.size
        val totalGap = gap * (n - 1)
        val bw = ((width - totalGap) / n).coerceAtLeast(1f)
        return values.mapIndexed { i, v ->
            val f = (v / top).coerceIn(0.0, 1.0).toFloat()
            val h = height * f
            Rect(i * (bw + gap), height - h, bw, h)
        }
    }

    /** The full-height slot behind each bar, for chart tracks. */
    fun barSlots(count: Int, width: Float, height: Float, gap: Float): List<Rect> {
        if (count == 0) return emptyList()
        val bw = ((width - gap * (count - 1)) / count).coerceAtLeast(1f)
        return (0 until count).map { Rect(it * (bw + gap), 0f, bw, height) }
    }

    /** Points of a line chart, inset by half the line thickness so the stroke stays inside. */
    fun linePoints(values: List<Double>, max: Double?, width: Float, height: Float, inset: Float): List<Point> {
        if (values.isEmpty()) return emptyList()
        val top = chartTop(values, max)
        val n = values.size
        val w = width - 2 * inset
        val h = height - 2 * inset
        return values.mapIndexed { i, v ->
            val f = (v / top).coerceIn(0.0, 1.0).toFloat()
            Point(inset + if (n == 1) w / 2 else w * i / (n - 1), inset + h * (1 - f))
        }
    }

    /** Level of each grid cell from 0 to 1, row by row. */
    fun gridLevels(node: GridNode, resolver: BindingResolver?): List<Float> {
        val cells = node.rows * node.cols
        val values = node.values
        if (values != null) {
            if (node.colors != null) return List(cells) { i -> if ((values.getOrNull(i) ?: 0.0) > 0.0) 1f else 0f }
            return List(cells) { i -> (values.getOrNull(i) ?: 0.0).coerceIn(0.0, 1.0).toFloat() }
        }
        val p = node.progress ?: return List(cells) { 0f }
        val fraction = resolver?.fraction(p) ?: (p.toFloatOrNull() ?: 0f)
        val lit = (fraction.coerceIn(0f, 1f) * cells).roundToInt()
        return List(cells) { if (it < lit) 1f else 0f }
    }

    /**
     * For a grid with a palette (a game board): each cell's colour, 0 for an empty cell and k for
     * colors[k - 1]. Null for grids without one.
     */
    fun gridColors(node: GridNode): IntArray? {
        val palette = node.colors ?: return null
        val values = node.values.orEmpty()
        return IntArray(node.rows * node.cols) { i ->
            val v = (values.getOrNull(i) ?: 0.0).roundToInt()
            if (v < 0 || v > palette.size) 0 else v
        }
    }

    /** Size of a grid node in dp. */
    fun gridSize(node: GridNode): Pair<Int, Int> =
        (node.cols * node.cell + (node.cols - 1) * node.gap) to (node.rows * node.cell + (node.rows - 1) * node.gap)

    /** Arc gauges sweep 270 degrees with the gap at the bottom. Angles in degrees, 0 = 3 o'clock, clockwise. */
    const val ARC_START = 135f
    const val ARC_SWEEP = 270f

    /**
     * Segments of a segmented bar, ring or arc, as (start, length) fractions of the whole,
     * with a small gap between them.
     */
    fun segments(count: Int, gapFraction: Float): List<Pair<Float, Float>> {
        if (count <= 1) return listOf(0f to 1f)
        val each = (1f - gapFraction * (count - 1)) / count
        return (0 until count).map { it * (each + gapFraction) to each.coerceAtLeast(0.001f) }
    }

    /** Gap between segments as a fraction of the whole: small, and smaller when there are many. */
    fun segmentGap(count: Int): Float = if (count <= 1) 0f else minOf(0.02f, 0.3f / count)

    /** Opacity of a grid cell's colour at a level above 0 (level 0 draws the track instead). */
    fun cellAlpha(level: Float): Float = 0.3f + 0.7f * level.coerceIn(0f, 1f)

    /** How many segments a fraction lights. */
    fun litSegments(count: Int, fraction: Float): Int = (fraction.coerceIn(0f, 1f) * count).roundToInt()

    /** Analog clock hand angles in degrees clockwise from 12 o'clock: hour, minute. */
    fun handAngles(hour: Int, minute: Int): Pair<Float, Float> {
        val m = minute.coerceIn(0, 59)
        return ((hour % 12) * 30f + m * 0.5f) to (m * 6f)
    }

    /** A point on a circle, with the angle in degrees clockwise from 12 o'clock. */
    fun onCircle(cx: Float, cy: Float, r: Float, degreesFromTop: Float): Point {
        val rad = (degreesFromTop - 90f) * PI.toFloat() / 180f
        return Point(cx + r * cos(rad), cy + r * sin(rad))
    }

    /** Start and end of a gradient line across a [w] x [h] box, CSS angle semantics. */
    fun gradientLine(angle: Int, w: Float, h: Float): Pair<Point, Point> {
        val rad = angle * PI / 180.0
        val dx = sin(rad).toFloat()
        val dy = -cos(rad).toFloat()
        val half = (kotlin.math.abs(w * dx) + kotlin.math.abs(h * dy)) / 2
        val cx = w / 2
        val cy = h / 2
        return Point(cx - dx * half, cy - dy * half) to Point(cx + dx * half, cy + dy * half)
    }
}
