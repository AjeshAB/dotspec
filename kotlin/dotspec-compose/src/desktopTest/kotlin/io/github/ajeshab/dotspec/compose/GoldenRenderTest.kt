package io.github.ajeshab.dotspec.compose

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.DotSpecJson
import io.github.ajeshab.dotspec.QuoteSnapshot
import io.github.ajeshab.dotspec.WeatherSnapshot
import kotlinx.datetime.TimeZone
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

/**
 * Renders every sample with the preview renderer at a fixed time and device state, and writes
 * PNGs to build/goldens for review. Fails if a sample doesn't render or renders blank.
 */
class GoldenRenderTest {
    private val device = DeviceSnapshot(
        now = Instant.parse("2026-12-18T08:35:00Z"),
        zone = TimeZone.of("Asia/Kolkata"),
        batteryLevel = 72,
        charging = false,
        weather = WeatherSnapshot(29, 31, 24, "Light rain", "rain", "Kochi"),
        quote = QuoteSnapshot("Small steps every day add up.", "DotSpec demo"),
    )

    /** A stand-in photo for image nodes: a warm diagonal gradient with a light disc, drawn in code. */
    private val photo: ImageBitmap by lazy {
        val size = 96
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(size, size)) }
        val bytes = ByteArray(size * size * 4)
        for (y in 0 until size) for (x in 0 until size) {
            val t = (x + y) / (2f * size)
            val dx = x - size * 0.65f
            val dy = y - size * 0.35f
            val sun = if (dx * dx + dy * dy < (size * 0.16f) * (size * 0.16f)) 1f else 0f
            val r = (40 + 180 * t + 35 * sun).toInt().coerceIn(0, 255)
            val g = (70 + 90 * t + 120 * sun).toInt().coerceIn(0, 255)
            val b = (120 - 60 * t + 100 * sun).toInt().coerceIn(0, 255)
            val i = (y * size + x) * 4
            bytes[i] = b.toByte(); bytes[i + 1] = g.toByte(); bytes[i + 2] = r.toByte(); bytes[i + 3] = 0xFF.toByte()
        }
        bitmap.installPixels(bytes)
        bitmap.asComposeImageBitmap()
    }

    @Test
    fun rendersAllSamples() {
        val samples = File(System.getProperty("dotspec.samples")).listFiles { f -> f.extension == "json" }!!.sorted()
        val out = File(System.getProperty("dotspec.goldens")).apply { mkdirs() }
        assertTrue(samples.size >= 31)
        val cell = 76
        val density = 2f
        samples.forEach { file ->
            val spec = when (val r = DotSpecJson.parse(file.readText())) {
                is DotSpecJson.ParseResult.Ok -> r.spec
                is DotSpecJson.ParseResult.Error -> fail("${file.name}: ${r.message}")
            }
            val w = (spec.size.columns * cell * density).toInt()
            val h = (spec.size.rows * cell * density).toInt()
            ImageComposeScene(w, h, Density(density)) { DotSpecPreview(spec, device, cellDp = cell, images = { photo }) }.use { scene ->
                val image = scene.render()
                val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, file.nameWithoutExtension + ".png").writeBytes(png)
                val pixels = Bitmap.makeFromImage(image)
                val distinct = buildSet {
                    for (x in 0 until w step 7) for (y in 0 until h step 7) add(pixels.getColor(x, y))
                }
                assertTrue(distinct.size > 2, "${file.name} rendered almost blank")
            }
        }
    }
}
