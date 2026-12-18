package io.github.ajeshab.dotspec.glance

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import io.github.ajeshab.dotspec.CellShape
import io.github.ajeshab.dotspec.ChartKind
import io.github.ajeshab.dotspec.ChartNode
import io.github.ajeshab.dotspec.ClockNode
import io.github.ajeshab.dotspec.DotMatrixFont
import io.github.ajeshab.dotspec.DotMatrixNode
import io.github.ajeshab.dotspec.GameNode
import io.github.ajeshab.dotspec.Games
import io.github.ajeshab.dotspec.Geometry
import io.github.ajeshab.dotspec.GridNode
import io.github.ajeshab.dotspec.ImageFit
import io.github.ajeshab.dotspec.TickKind
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bitmaps for what Glance cannot draw itself: rings, arcs, perfect circles on API < 31, and
 * the v2 charts, grids, dot-matrix text, clock faces, gradients and images. They follow the
 * shared [Geometry] maths, so they match the Compose and SwiftUI renderers.
 * Colours are 0xAARRGGBB, sizes in dp unless named px.
 */
internal object Bitmaps {
    private fun px(dp: Int, density: Float) = (dp * density).roundToInt().coerceAtLeast(1)

    private fun blank(w: Int, h: Int) = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Multiplies the colour's alpha by [f]. */
    fun withAlpha(color: Int, f: Float): Int {
        val a = ((color ushr 24) * f.coerceIn(0f, 1f)).roundToInt()
        return (a shl 24) or (color and 0xFFFFFF)
    }

    /**
     * A progress ring or arc. [fraction] 0..1. A ring starts at 12 o'clock ([start] -90,
     * [sweep] 360); an arc uses Geometry.ARC_START and ARC_SWEEP. [segments] above 1 splits it.
     */
    fun ring(
        fraction: Float, sizeDp: Int, thicknessDp: Int, color: Int, track: Int, density: Float,
        start: Float = -90f, sweep: Float = 360f, segments: Int = 0,
    ): Bitmap {
        val px = px(sizeDp, density)
        val stroke = thicknessDp * density
        val bmp = blank(px, px)
        val canvas = Canvas(bmp)
        val inset = stroke / 2f
        val oval = RectF(inset, inset, px - inset, px - inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        if (segments > 1) {
            paint.strokeCap = Paint.Cap.BUTT
            val lit = Geometry.litSegments(segments, fraction)
            Geometry.segments(segments, Geometry.segmentGap(segments)).forEachIndexed { i, (s0, len) ->
                paint.color = if (i < lit) color else track
                canvas.drawArc(oval, start + sweep * s0, sweep * len, false, paint)
            }
            return bmp
        }
        paint.color = track
        // A full ring's track starts at 0 (as in v1); it makes no visible difference.
        canvas.drawArc(oval, if (sweep >= 360f) 0f else start, sweep, false, paint)
        val done = sweep * fraction.coerceIn(0f, 1f)
        if (done > 0f) {
            paint.color = color
            canvas.drawArc(oval, start, done, false, paint)
        }
        return bmp
    }

    fun dot(sizeDp: Int, color: Int, density: Float): Bitmap {
        val px = px(sizeDp, density)
        val bmp = blank(px, px)
        Canvas(bmp).drawCircle(px / 2f, px / 2f, px / 2f, fill(color))
        return bmp
    }

    /** A box filled with a linear gradient (CSS angle), its corners rounded by [radiusDp]. */
    fun gradient(wDp: Int, hDp: Int, colors: IntArray, angle: Int, radiusDp: Float, density: Float): Bitmap {
        val w = px(wDp, density)
        val h = px(hDp, density)
        val bmp = blank(w, h)
        val (a, b) = Geometry.gradientLine(angle, w.toFloat(), h.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(a.x, a.y, b.x, b.y, colors, null, Shader.TileMode.CLAMP)
        }
        val r = min(radiusDp * density, min(w, h) / 2f)
        Canvas(bmp).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
        return bmp
    }

    /** A bar, line or area chart drawn into a [wDp] wide box. Colours: main, dim, track (0 for none). */
    fun chart(node: ChartNode, wDp: Int, main: Int, dim: Int, track: Int?, density: Float): Bitmap {
        val w = px(wDp, density).toFloat()
        val h = px(node.height, density).toFloat()
        val bmp = blank(w.toInt(), h.toInt())
        val canvas = Canvas(bmp)
        val gap = node.gap * density
        val radius = node.radius * density
        when (node.kind) {
            ChartKind.BAR -> {
                if (track != null) {
                    val p = fill(track)
                    Geometry.barSlots(node.values.size, w, h, gap).forEach { r ->
                        val c = min(radius, r.w / 2)
                        canvas.drawRoundRect(RectF(r.x, r.y, r.x + r.w, r.y + r.h), c, c, p)
                    }
                }
                Geometry.bars(node.values, node.max, w, h, gap).forEachIndexed { i, r ->
                    if (r.h <= 0f) return@forEachIndexed
                    val hi = node.highlight
                    val c = min(radius, min(r.w / 2, r.h / 2))
                    canvas.drawRoundRect(RectF(r.x, r.y, r.x + r.w, r.y + r.h), c, c, fill(if (hi == null || hi == i) main else dim))
                }
            }
            ChartKind.LINE, ChartKind.AREA -> {
                val t = node.thickness * density
                val pts = Geometry.linePoints(node.values, node.max, w, h, t / 2)
                if (pts.isEmpty()) return bmp
                val line = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                if (node.kind == ChartKind.AREA) {
                    val area = Path(line).apply {
                        lineTo(pts.last().x, h)
                        lineTo(pts.first().x, h)
                        close()
                    }
                    canvas.drawPath(area, fill(withAlpha(main, 0.25f)))
                }
                canvas.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = main
                    style = Paint.Style.STROKE
                    strokeWidth = t
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
                node.highlight?.let { hi -> pts.getOrNull(hi)?.let { canvas.drawCircle(it.x, it.y, t * 2, fill(main)) } }
            }
        }
        return bmp
    }

    private fun cell(canvas: Canvas, shape: CellShape, x: Float, y: Float, side: Float, corner: Float, paint: Paint) {
        when (shape) {
            CellShape.DOT -> canvas.drawCircle(x + side / 2, y + side / 2, side / 2, paint)
            CellShape.SQUARE -> canvas.drawRoundRect(RectF(x, y, x + side, y + side), corner, corner, paint)
        }
    }

    /** A grid of dots or squares; [levels] row by row, 0 draws the track. */
    fun grid(node: GridNode, levels: List<Float>, main: Int, track: Int, density: Float): Bitmap {
        val (wDp, hDp) = Geometry.gridSize(node)
        val bmp = blank(px(wDp, density), px(hDp, density))
        val canvas = Canvas(bmp)
        val side = node.cell * density
        val step = (node.cell + node.gap) * density
        for (r in 0 until node.rows) for (c in 0 until node.cols) {
            val level = levels[r * node.cols + c]
            val paint = fill(if (level > 0f) withAlpha(main, Geometry.cellAlpha(level)) else track)
            cell(canvas, node.shape, c * step, r * step, side, side / 4, paint)
        }
        return bmp
    }

    /**
     * A game board: [cells] row by row from Games.paint, where n draws sprites[n - 1] (a colour
     * and a cell shape) and 0 draws the track.
     */
    fun game(node: GameNode, cells: IntArray, sprites: List<Pair<Int, CellShape>>, track: Int, density: Float): Bitmap {
        val (wDp, hDp) = Games.boardSize(node)
        val bmp = blank(px(wDp, density), px(hDp, density))
        val canvas = Canvas(bmp)
        val side = node.cell * density
        val step = (node.cell + node.gap) * density
        val paints = sprites.map { fill(it.first) to it.second }
        val empty = fill(track)
        for (r in 0 until node.rows) for (c in 0 until node.cols) {
            val (paint, shape) = paints.getOrNull(cells.getOrElse(r * node.cols + c) { 0 } - 1) ?: (empty to node.shape)
            cell(canvas, shape, c * step, r * step, side, side / 4, paint)
        }
        return bmp
    }

    /** A v2 game board ([cells] row by row, from Games.cells). */
    fun game(node: GameNode, cells: IntArray, main: Int, target: Int, track: Int, density: Float): Bitmap {
        val (wDp, hDp) = Games.boardSize(node)
        val bmp = blank(px(wDp, density), px(hDp, density))
        val canvas = Canvas(bmp)
        val side = node.cell * density
        val step = (node.cell + node.gap) * density
        val head = fill(main)
        val body = fill(withAlpha(main, 0.6f))
        val food = fill(target)
        val empty = fill(track)
        for (r in 0 until node.rows) for (c in 0 until node.cols) {
            val paint = when (cells.getOrElse(r * node.cols + c) { io.github.ajeshab.dotspec.GameCellKind.EMPTY }) {
                io.github.ajeshab.dotspec.GameCellKind.HEAD, io.github.ajeshab.dotspec.GameCellKind.SHOT -> head
                io.github.ajeshab.dotspec.GameCellKind.BODY -> body
                io.github.ajeshab.dotspec.GameCellKind.TARGET -> food
                else -> empty
            }
            cell(canvas, node.shape, c * step, r * step, side, side / 4, paint)
        }
        return bmp
    }

    /** Text as a 5x7 dot-matrix display. [off] colours unlit dots, or null to leave them out. */
    fun dotMatrix(node: DotMatrixNode, text: String, on: Int, off: Int?, density: Float): Bitmap {
        val layout = DotMatrixFont.layout(text)
        val (wDp, hDp) = DotMatrixFont.sizeDp(layout.cols, node.dot, node.gap)
        val bmp = blank(px(wDp, density), px(hDp, density))
        val canvas = Canvas(bmp)
        val side = node.dot * density
        val step = (node.dot + node.gap) * density
        val onPaint = fill(on)
        val offPaint = off?.let { fill(it) }
        for (r in 0 until layout.rows) for (c in 0 until layout.cols) {
            val paint = if (layout.lit[r][c]) onPaint else offPaint ?: continue
            cell(canvas, node.shape, c * step, r * step, side, 0f, paint)
        }
        return bmp
    }

    /** The clock's face and ticks, with no hands. */
    fun clockDial(node: ClockNode, face: Int?, tick: Int, density: Float): Bitmap {
        val px = px(node.size, density)
        val bmp = blank(px, px)
        val canvas = Canvas(bmp)
        val s = px.toFloat()
        val c = s / 2
        face?.let { canvas.drawCircle(c, c, c, fill(it)) }
        val count = when (node.ticks) {
            TickKind.NONE -> 0
            TickKind.HOURS -> 12
            TickKind.MINUTES -> 60
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tick
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until count) {
            val major = node.ticks == TickKind.HOURS || i % 5 == 0
            val len = s * if (major) 0.08f else 0.04f
            val deg = i * 360f / count
            val a = Geometry.onCircle(c, c, c - s * 0.06f, deg)
            val b = Geometry.onCircle(c, c, c - s * 0.06f - len, deg)
            paint.strokeWidth = max(1f, s * if (major) 0.025f else 0.012f)
            canvas.drawLine(a.x, a.y, b.x, b.y, paint)
        }
        return bmp
    }

    /**
     * One clock hand as a full-size square bitmap pointing at [degrees] (0 is 12 o'clock).
     * [lengthOfRadius] is 0.5 for the hour hand and 0.75 for the minute hand; [widthOfSize]
     * 0.05 and 0.035. [centreDot] adds the centre dot.
     */
    fun clockHand(
        sizeDp: Int, degrees: Float, lengthOfRadius: Float, widthOfSize: Float, color: Int,
        centreDot: Boolean, density: Float,
    ): Bitmap {
        val px = px(sizeDp, density)
        val bmp = blank(px, px)
        val canvas = Canvas(bmp)
        val s = px.toFloat()
        val c = s / 2
        val p = Geometry.onCircle(c, c, c * lengthOfRadius, degrees)
        canvas.drawLine(c, c, p.x, p.y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = s * widthOfSize
            strokeCap = Paint.Cap.ROUND
        })
        if (centreDot) canvas.drawCircle(c, c, s * 0.04f, fill(color))
        return bmp
    }

    /** The whole clock at one moment, for launchers below Android 12. */
    fun clock(node: ClockNode, hour: Int, minute: Int, face: Int?, tick: Int, hands: Int, accent: Int, density: Float): Bitmap {
        val (h, m) = Geometry.handAngles(hour, minute)
        val bmp = clockDial(node, face, tick, density)
        val canvas = Canvas(bmp)
        canvas.drawBitmap(clockHand(node.size, h, 0.5f, 0.05f, hands, false, density), 0f, 0f, null)
        canvas.drawBitmap(clockHand(node.size, m, 0.75f, 0.035f, accent, true, density), 0f, 0f, null)
        return bmp
    }

    /**
     * The host's picture scaled into a [wDp] x [hDp] box (cover crops, contain letterboxes),
     * with corners rounded, a cheap blur and the scrim colour baked in, so it looks the same on
     * every launcher. Keeps the bitmap no bigger than the box, which RemoteViews needs.
     */
    fun image(
        src: Bitmap, wDp: Int, hDp: Int, fit: ImageFit, radiusDp: Float, blurDp: Int, scrim: Int?, density: Float,
    ): Bitmap {
        val w = px(wDp, density)
        val h = px(hDp, density)
        val out = blank(w, h)
        val canvas = Canvas(out)
        val scale = if (fit == ImageFit.COVER) max(w / src.width.toFloat(), h / src.height.toFloat())
        else min(w / src.width.toFloat(), h / src.height.toFloat())
        val dw = src.width * scale
        val dh = src.height * scale
        var picture = src
        if (blurDp > 0) {
            // Shrink and grow again: a soft blur that RemoteViews can show without RenderScript.
            val factor = (blurDp * density / 2f).coerceAtLeast(2f)
            val sw = (dw / factor).roundToInt().coerceAtLeast(1)
            val sh = (dh / factor).roundToInt().coerceAtLeast(1)
            picture = Bitmap.createScaledBitmap(src, sw, sh, true)
        }
        val r = min(radiusDp * density, min(w, h) / 2f)
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, Path.Direction.CW) }
        canvas.clipPath(clip)
        val dst = RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2)
        canvas.drawBitmap(picture, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        scrim?.let { canvas.drawColor(it) }
        return out
    }
}
