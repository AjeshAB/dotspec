package io.github.ajeshab.dotwidget.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ajeshab.dotwidget.compose.JsWidgetPreview
import io.github.ajeshab.dotwidget.glance.AndroidSystemInfo
import io.github.ajeshab.dotwidget.js.WidgetQuote
import io.github.ajeshab.dotwidget.js.WidgetRuntime
import io.github.ajeshab.dotwidget.js.WidgetWeather
import io.github.ajeshab.dotwidget.quickjs.QuickJsEngineFactory
import kotlinx.coroutines.delay

/** A gallery of every bundled sample, live: buttons work and games play. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { Gallery() }
        }
    }
}

@Composable
private fun Gallery() {
    val context = LocalContext.current
    val samples = remember { Samples.all(context) }
    val photo = remember { DemoPhoto.bitmap.asImageBitmap() }
    val runtime = remember { WidgetRuntime(QuickJsEngineFactory) }
    var system by remember { mutableStateOf(AndroidSystemInfo.read(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            system = AndroidSystemInfo.read(context)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0B0B0E)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Text(
                "DotWidget samples, written in JavaScript. Add the DotWidget widgets to your home screen and tap one to switch designs.",
                color = Color(0xFFCCCCCC),
            )
        }
        items(samples, key = { it.file }) { sample ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sample.title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                JsWidgetPreview(
                    source = sample.source,
                    size = sample.size,
                    runtime = runtime,
                    modifier = Modifier.padding(top = 2.dp),
                    system = system,
                    weather = WidgetWeather(27, 31, 24, "Partly cloudy", "cloud", "Demo city"),
                    quote = WidgetQuote("Small steps every day.", "DotWidget demo"),
                    interactive = true,
                    platform = "android",
                    images = { photo },
                )
            }
        }
    }
}
