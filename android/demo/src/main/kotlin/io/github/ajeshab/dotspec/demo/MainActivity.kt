package io.github.ajeshab.dotspec.demo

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
import io.github.ajeshab.dotspec.compose.DotSpecPreview
import io.github.ajeshab.dotspec.glance.AndroidDevice
import kotlinx.coroutines.delay

/** A gallery of every bundled sample, drawn with the Compose preview renderer. */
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
    var device by remember { mutableStateOf(AndroidDevice.snapshot(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            device = AndroidDevice.snapshot(context)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0B0B0E)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Text(
                "DotSpec samples. Add the DotSpec widgets to your home screen and tap one to switch designs.",
                color = Color(0xFFCCCCCC),
            )
        }
        items(samples, key = { it.file }) { sample ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sample.title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                DotSpecPreview(
                    spec = sample.spec,
                    device = device,
                    modifier = Modifier.padding(top = 2.dp),
                    images = { photo },
                )
            }
        }
    }
}
