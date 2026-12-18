package io.github.ajeshab.dotspec.compose

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.DotSpecJson
import io.github.ajeshab.dotspec.QuoteSnapshot
import io.github.ajeshab.dotspec.WeatherSnapshot
import kotlinx.datetime.TimeZone
import org.jetbrains.skia.EncodedImageFormat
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

    @Test
    fun rendersAllSamples() {
        val samples = File(System.getProperty("dotspec.samples")).listFiles { f -> f.extension == "json" }!!.sorted()
        val out = File(System.getProperty("dotspec.goldens")).apply { mkdirs() }
        assertTrue(samples.size >= 20)
        val cell = 76
        val density = 2f
        samples.forEach { file ->
            val spec = when (val r = DotSpecJson.parse(file.readText())) {
                is DotSpecJson.ParseResult.Ok -> r.spec
                is DotSpecJson.ParseResult.Error -> fail("${file.name}: ${r.message}")
            }
            val w = (spec.size.columns * cell * density).toInt()
            val h = (spec.size.rows * cell * density).toInt()
            ImageComposeScene(w, h, Density(density)) { DotSpecPreview(spec, device, cellDp = cell) }.use { scene ->
                val image = scene.render()
                val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, file.nameWithoutExtension + ".png").writeBytes(png)
                val pixels = org.jetbrains.skia.Bitmap.makeFromImage(image)
                val distinct = buildSet {
                    for (x in 0 until w step 7) for (y in 0 until h step 7) add(pixels.getColor(x, y))
                }
                assertTrue(distinct.size > 2, "${file.name} rendered almost blank")
            }
        }
    }
}
