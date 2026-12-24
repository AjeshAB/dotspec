package io.github.ajeshab.dotwidget.demo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader

/**
 * The demo has no photos, so image nodes get this drawn stand-in: an evening sky with a sun
 * and hills. A real app supplies the user's own pictures by src key.
 */
object DemoPhoto {
    val bitmap: Bitmap by lazy {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val sky = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), 0xFF2B3A67.toInt(), 0xFFF29E6D.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), sky)
        canvas.drawCircle(size * 0.66f, size * 0.55f, size * 0.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE3A3.toInt() })
        val hills = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1C2433.toInt() }
        canvas.drawCircle(size * 0.2f, size * 1.15f, size * 0.55f, hills)
        canvas.drawCircle(size * 0.85f, size * 1.25f, size * 0.6f, hills)
        bmp
    }
}
