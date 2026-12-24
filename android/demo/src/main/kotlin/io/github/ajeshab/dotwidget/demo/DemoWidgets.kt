package io.github.ajeshab.dotwidget.demo

import android.app.Application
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
import io.github.ajeshab.dotwidget.WidgetSize
import io.github.ajeshab.dotwidget.glance.JsAppWidget
import io.github.ajeshab.dotwidget.glance.JsWidgetRecord
import io.github.ajeshab.dotwidget.glance.JsWidgetStore
import io.github.ajeshab.dotwidget.glance.JsWidgets
import io.github.ajeshab.dotwidget.js.WidgetQuote
import io.github.ajeshab.dotwidget.js.WidgetWeather
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class DemoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        JsWidgets.install(this, DemoStore, listOf(SmallWidget(), MediumWidget(), LargeWidget()))
    }
}

/**
 * Shows the bundled samples of one size. Each placed widget remembers which sample it is on;
 * a tap outside the widget's own buttons moves it to the next one.
 */
abstract class DemoWidget(size: WidgetSize) : JsAppWidget() {
    override val fixedSize: WidgetSize = size

    override suspend fun image(context: Context, key: String): Bitmap = DemoPhoto.bitmap

    override fun onClick(context: Context, id: GlanceId): Action = actionRunCallback<NextSample>()
}

class SmallWidget : DemoWidget(WidgetSize.SMALL)
class MediumWidget : DemoWidget(WidgetSize.MEDIUM)
class LargeWidget : DemoWidget(WidgetSize.LARGE)

class SmallReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = SmallWidget() }
class MediumReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MediumWidget() }
class LargeReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LargeWidget() }

/** Which sample each placed widget shows, and each sample's state. */
object DemoStore : JsWidgetStore {
    private fun prefs(context: Context) = context.getSharedPreferences("dotwidget_demo", Context.MODE_PRIVATE)

    fun sizeOf(context: Context, appWidgetId: Int): WidgetSize? {
        val manager = android.appwidget.AppWidgetManager.getInstance(context)
        val provider = manager.getAppWidgetInfo(appWidgetId)?.provider?.className ?: return null
        return when (provider) {
            SmallReceiver::class.java.name -> WidgetSize.SMALL
            MediumReceiver::class.java.name -> WidgetSize.MEDIUM
            LargeReceiver::class.java.name -> WidgetSize.LARGE
            else -> null
        }
    }

    fun next(context: Context, appWidgetId: Int) {
        prefs(context).edit().putInt("pos_$appWidgetId", prefs(context).getInt("pos_$appWidgetId", 0) + 1).apply()
    }

    override suspend fun widgetFor(context: Context, appWidgetId: Int): JsWidgetRecord? {
        val size = sizeOf(context, appWidgetId) ?: return null
        val samples = Samples.forSize(context, size)
        if (samples.isEmpty()) return null
        val sample = samples[prefs(context).getInt("pos_$appWidgetId", 0) % samples.size]
        val state = prefs(context).getString("state_${appWidgetId}_${sample.file}", null)?.let { Json.parseToJsonElement(it) }
        return JsWidgetRecord(key = sample.file, source = sample.source, state = state)
    }

    override suspend fun saveState(context: Context, appWidgetId: Int, key: String, state: JsonElement) {
        prefs(context).edit().putString("state_${appWidgetId}_$key", state.toString()).apply()
    }

    // The demo has no weather service, so it shows fixed sample values.
    override suspend fun weather(context: Context) = WidgetWeather(27, 31, 24, "Partly cloudy", "cloud", "Demo city")
    override suspend fun quote(context: Context) = WidgetQuote("Small steps every day.", "DotWidget demo")
}

/** Moves the tapped widget to its next sample. */
class NextSample : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        DemoStore.next(context, id)
        JsWidgets.render(context, id)
        JsWidgets.update(context, id)
    }
}
