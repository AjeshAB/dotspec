package io.github.ajeshab.dotwidget.glance

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.github.ajeshab.dotwidget.js.SystemInfo

/**
 * Reads the phone data JavaScript widgets see as ctx.system. Everything here works without a
 * runtime permission; the network part needs ACCESS_NETWORK_STATE, which this library declares.
 * Each part is read on its own, so one that fails is just left out.
 */
object AndroidSystemInfo {
    fun read(context: Context, uses: Collection<String>? = null): SystemInfo {
        val app = context.applicationContext
        fun wants(c: String) = uses == null || c in uses
        return SystemInfo(
            battery = if (wants("battery")) runCatching { battery(app) }.getOrNull() else null,
            storage = if (wants("storage")) runCatching { storage() }.getOrNull() else null,
            memory = if (wants("memory")) runCatching { memory(app) }.getOrNull() else null,
            network = if (wants("network")) runCatching { network(app) }.getOrNull() else null,
            power = if (wants("power") || wants("battery")) runCatching { power(app) }.getOrNull() else null,
            audio = if (wants("audio")) runCatching { audio(app) }.getOrNull() else null,
            alarm = if (wants("alarm")) runCatching { SystemInfo.Alarm(app.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime) }.getOrNull() else null,
            dnd = if (wants("dnd")) runCatching { dnd(app) }.getOrNull() else null,
            device = if (wants("device")) runCatching { device(app) }.getOrNull() else null,
        )
    }

    private fun battery(context: Context): SystemInfo.Battery? {
        val bm = context.getSystemService(BatteryManager::class.java)
        val sticky = ContextCompat.registerReceiver(context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            ?: sticky?.let { i ->
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (l >= 0 && s > 0) l * 100 / s else null
            } ?: return null
        val plugged = when (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            8 -> "dock" // BATTERY_PLUGGED_DOCK, API 33
            else -> null
        }
        val temp = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.let { it / 10.0 }
        val health = when (sticky?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "dead"
            BatteryManager.BATTERY_HEALTH_COLD -> "cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE, BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "failure"
            else -> null
        }
        val pm = context.getSystemService(PowerManager::class.java)
        return SystemInfo.Battery(
            level = level,
            fraction = level / 100.0,
            charging = bm?.isCharging == true || plugged != null,
            plugged = plugged,
            saver = pm?.isPowerSaveMode == true,
            temperature = temp,
            health = health,
        )
    }

    private fun storage(): SystemInfo.Storage {
        val fs = StatFs(Environment.getDataDirectory().path)
        val total = fs.totalBytes
        val free = fs.availableBytes
        val used = (total - free).coerceAtLeast(0)
        return SystemInfo.Storage(total, free, used, if (total > 0) used.toDouble() / total else 0.0)
    }

    private fun memory(context: Context): SystemInfo.Memory? {
        val am = context.getSystemService(ActivityManager::class.java) ?: return null
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val used = (info.totalMem - info.availMem).coerceAtLeast(0)
        return SystemInfo.Memory(info.totalMem, info.availMem, if (info.totalMem > 0) used.toDouble() / info.totalMem else null, info.lowMemory)
    }

    private fun network(context: Context): SystemInfo.Network {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            ?: return SystemInfo.Network(connected = false, type = "none")
        val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            vpn -> "vpn"
            else -> "other"
        }
        return SystemInfo.Network(
            connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            type = type,
            metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            vpn = vpn,
        )
    }

    private fun power(context: Context): SystemInfo.Power {
        val pm = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= 29 && pm != null) {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE, PowerManager.THERMAL_STATUS_LIGHT -> "nominal"
                PowerManager.THERMAL_STATUS_MODERATE -> "fair"
                PowerManager.THERMAL_STATUS_SEVERE -> "serious"
                else -> "critical"
            }
        } else "nominal"
        return SystemInfo.Power(saver = pm?.isPowerSaveMode == true, thermal = thermal, interactive = pm?.isInteractive)
    }

    private fun audio(context: Context): SystemInfo.Audio? {
        val am = context.getSystemService(AudioManager::class.java) ?: return null
        val ringer = when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "silent"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            else -> "normal"
        }
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volume = if (max > 0) am.getStreamVolume(AudioManager.STREAM_MUSIC).toDouble() / max else null
        val headphones = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        return SystemInfo.Audio(ringer, volume, headphones)
    }

    private fun dnd(context: Context): SystemInfo.Dnd? {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return null
        val f = nm.currentInterruptionFilter
        return SystemInfo.Dnd(on = f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
    }

    private fun device(context: Context): SystemInfo.Device {
        val brightness = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255.0 }.getOrNull()
        return SystemInfo.Device(
            platform = "android",
            model = Build.MODEL.orEmpty().take(40),
            os = "Android",
            osVersion = Build.VERSION.RELEASE.orEmpty(),
            uptimeMs = SystemClock.elapsedRealtime(),
            brightness = brightness?.coerceIn(0.0, 1.0),
        )
    }
}
