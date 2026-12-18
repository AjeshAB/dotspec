package io.github.ajeshab.dotspec.glance

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/** Small bitmaps for shapes Glance cannot draw itself (rings, perfect circles on API < 31). */
internal object Bitmaps {
    /** A progress ring. [fraction] 0..1, colours are 0xAARRGGBB, sizes in dp. */
    fun ring(fraction: Float, sizeDp: Int, thicknessDp: Int, color: Int, track: Int, density: Float): Bitmap {
        val px = (sizeDp * density).roundToInt().coerceAtLeast(1)
        val stroke = thicknessDp * density
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = stroke / 2f
        val oval = RectF(inset, inset, px - inset, px - inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        paint.color = track
        canvas.drawArc(oval, 0f, 360f, false, paint)
        val sweep = 360f * fraction.coerceIn(0f, 1f)
        if (sweep > 0f) {
            paint.color = color
            canvas.drawArc(oval, -90f, sweep, false, paint)
        }
        return bmp
    }

    fun dot(sizeDp: Int, color: Int, density: Float): Bitmap {
        val px = (sizeDp * density).roundToInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        Canvas(bmp).drawCircle(px / 2f, px / 2f, px / 2f, paint)
        return bmp
    }
}
