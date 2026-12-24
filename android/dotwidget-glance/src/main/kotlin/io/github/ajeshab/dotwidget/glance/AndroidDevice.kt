package io.github.ajeshab.dotwidget.glance

import android.content.Context
import android.os.BatteryManager
import io.github.ajeshab.dotwidget.DeviceSnapshot
import io.github.ajeshab.dotwidget.QuoteSnapshot
import io.github.ajeshab.dotwidget.WeatherSnapshot
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** Builds the [DeviceSnapshot] a widget renders with. */
object AndroidDevice {
    /**
     * Time, zone and battery read now. Pass weather and quote from a cache your app fills:
     * widgets should not make network calls while they render.
     */
    fun snapshot(context: Context, weather: WeatherSnapshot? = null, quote: QuoteSnapshot? = null): DeviceSnapshot {
        val battery = context.getSystemService(BatteryManager::class.java)
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        return DeviceSnapshot(
            now = Clock.System.now(),
            zone = TimeZone.currentSystemDefault(),
            batteryLevel = level,
            charging = battery?.isCharging == true,
            weather = weather,
            quote = quote,
        )
    }
}
