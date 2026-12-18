package io.github.ajeshab.dotspec.demo

import android.content.Context
import android.graphics.Bitmap
import androidx.glance.GlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import io.github.ajeshab.dotspec.DeviceSnapshot
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.QuoteSnapshot
import io.github.ajeshab.dotspec.WeatherSnapshot
import io.github.ajeshab.dotspec.WidgetSize
import io.github.ajeshab.dotspec.glance.AndroidDevice
import io.github.ajeshab.dotspec.glance.DotSpecAppWidget

/**
 * Shows the bundled samples of one size. Each placed widget remembers which sample it is on,
 * and a tap moves it to the next one.
 */
abstract class DemoWidget(private val size: WidgetSize) : DotSpecAppWidget() {

    override suspend fun loadSpec(context: Context, id: GlanceId): DotSpec? {
        val samples = Samples.forSize(context, size)
        if (samples.isEmpty()) return null
        return samples[Positions.get(context, key(context, id)) % samples.size].spec
    }

    // The demo has no weather service, so it shows fixed sample values.
    override suspend fun device(context: Context): DeviceSnapshot = AndroidDevice.snapshot(
        context,
        weather = WeatherSnapshot(tempC = 27, highC = 31, lowC = 24, condition = "Partly cloudy", icon = "cloud", place = "Demo city"),
        quote = QuoteSnapshot(text = "Small steps every day.", author = "DotSpec demo"),
    )

    override suspend fun image(context: Context, key: String): Bitmap = DemoPhoto.bitmap

    override fun onClick(context: Context, id: GlanceId): Action = actionRunCallback<NextSample>()

    fun key(context: Context, id: GlanceId): String =
        "${size.name}-${GlanceAppWidgetManager(context).getAppWidgetId(id)}"
}

class SmallWidget : DemoWidget(WidgetSize.SMALL)
class MediumWidget : DemoWidget(WidgetSize.MEDIUM)
class LargeWidget : DemoWidget(WidgetSize.LARGE)

class SmallReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SmallWidget() }
class MediumReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MediumWidget() }
class LargeReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LargeWidget() }

/** Moves the tapped widget to its next sample. */
class NextSample : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val manager = GlanceAppWidgetManager(context)
        for (widget in listOf(SmallWidget(), MediumWidget(), LargeWidget())) {
            if (glanceId in manager.getGlanceIds(widget.javaClass)) {
                val key = widget.key(context, glanceId)
                Positions.set(context, key, Positions.get(context, key) + 1)
                widget.update(context, glanceId)
                return
            }
        }
    }
}

/** Which sample each placed widget shows. */
private object Positions {
    private fun prefs(context: Context) = context.getSharedPreferences("dotspec_demo_positions", Context.MODE_PRIVATE)
    fun get(context: Context, key: String): Int = prefs(context).getInt(key, 0)
    fun set(context: Context, key: String, value: Int) = prefs(context).edit().putInt(key, value).apply()
}
