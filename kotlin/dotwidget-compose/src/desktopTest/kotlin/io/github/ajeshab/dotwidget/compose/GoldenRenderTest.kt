package io.github.ajeshab.dotwidget.compose

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import io.github.ajeshab.dotwidget.DeviceSnapshot
import io.github.ajeshab.dotwidget.js.SystemInfo
import io.github.ajeshab.dotwidget.js.WidgetInput
import io.github.ajeshab.dotwidget.js.WidgetQuote
import io.github.ajeshab.dotwidget.js.WidgetRuntime
import io.github.ajeshab.dotwidget.js.WidgetWeather
import io.github.ajeshab.dotwidget.quickjs.QuickJsEngineFactory
import kotlinx.coroutines.runBlocking
import io.github.ajeshab.dotwidget.QuoteSnapshot
import io.github.ajeshab.dotwidget.WeatherSnapshot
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
 * Runs every JavaScript sample at every size it supports, draws the tree with the preview renderer
 * at a fixed time and device state, and writes PNGs to build/goldens for review. Fails if a sample
 * doesn't render or renders blank.
 */
class GoldenRenderTest {
    private val device = DeviceSnapshot(
        now = Instant.parse("2026-12-18T08:35:00Z"),
        zone = TimeZone.of("Asia/Kolkata"),
        batteryLevel = 72,
        charging = false,
        weather = WeatherSnapshot(29, 31, 24, "Light rain", "rain", "Kochi"),
        quote = QuoteSnapshot("Small steps every day add up.", "DotWidget demo"),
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
        val samples = File(System.getProperty("dotwidget.samples")).listFiles { f -> f.extension == "js" }!!.sorted()
        val out = File(System.getProperty("dotwidget.goldens")).apply { mkdirs() }
        assertTrue(samples.size >= 40)
        val runtime = WidgetRuntime(QuickJsEngineFactory)
        val cell = 76
        val density = 2f
        samples.forEach { file ->
            val trees = runBlocking {
                runtime.session(file.readText()) {
                    info.sizes.map { size ->
                        val r = render(
                            WidgetInput(
                                size = size, now = device.now, zone = "Asia/Kolkata", system = SystemInfo.sample,
                                weather = WidgetWeather(29, 31, 24, "Light rain", "rain", "Kochi"),
                                quote = WidgetQuote("Small steps every day add up.", "DotWidget demo"),
                            ),
                        )
                        r.spec ?: fail("${file.name} $size: ${r.problems()}")
                    }
                }
            }
            trees.forEach { spec ->
                val w = (spec.size.columns * cell * density).toInt()
                val h = (spec.size.rows * cell * density).toInt()
                ImageComposeScene(w, h, Density(density)) { DotWidgetPreview(spec, device, cellDp = cell, images = { photo }) }.use { scene ->
                    val image = scene.render()
                    val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                    File(out, file.nameWithoutExtension + "-" + spec.size.id + ".png").writeBytes(png)
                    val pixels = Bitmap.makeFromImage(image)
                    val distinct = buildSet {
                        for (x in 0 until w step 7) for (y in 0 until h step 7) add(pixels.getColor(x, y))
                    }
                    assertTrue(distinct.size > 2, "${file.name} ${spec.size} rendered almost blank")
                }
            }
        }
    }
}
