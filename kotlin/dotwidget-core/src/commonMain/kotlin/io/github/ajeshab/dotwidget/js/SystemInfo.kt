package io.github.ajeshab.dotwidget.js

import kotlinx.serialization.Serializable

/**
 * Phone data a widget can read as ctx.system. Hosts fill what their platform allows and leave
 * the rest null; a widget only sees the parts it lists in uses. Nothing here needs a runtime
 * permission on Android or iOS.
 */
@Serializable
data class SystemInfo(
    val battery: Battery? = null,
    val storage: Storage? = null,
    val memory: Memory? = null,
    val network: Network? = null,
    val power: Power? = null,
    val audio: Audio? = null,
    val alarm: Alarm? = null,
    val dnd: Dnd? = null,
    val device: Device? = null,
) {
    @Serializable
    data class Battery(
        /** 0 to 100. */
        val level: Int,
        val fraction: Double,
        val charging: Boolean,
        /** ac, usb, wireless, dock, or null when not plugged in or unknown. */
        val plugged: String? = null,
        /** Battery saver or Low Power Mode. */
        val saver: Boolean = false,
        /** Degrees Celsius (Android). */
        val temperature: Double? = null,
        /** good, overheat, dead, cold, failure (Android). */
        val health: String? = null,
    )

    @Serializable
    data class Storage(val totalBytes: Long, val freeBytes: Long, val usedBytes: Long, val usedFraction: Double)

    @Serializable
    data class Memory(
        val totalBytes: Long,
        /** Null where the platform doesn't say (iOS widgets). */
        val availBytes: Long? = null,
        val usedFraction: Double? = null,
        val low: Boolean = false,
    )

    @Serializable
    data class Network(
        val connected: Boolean,
        /** wifi, cellular, ethernet, vpn, other or none. */
        val type: String,
        val metered: Boolean = false,
        val vpn: Boolean = false,
    )

    @Serializable
    data class Power(
        val saver: Boolean = false,
        /** nominal, fair, serious, critical. */
        val thermal: String = "nominal",
        /** Whether the screen is on (Android). */
        val interactive: Boolean? = null,
    )

    @Serializable
    data class Audio(
        /** normal, vibrate, silent. */
        val ringer: String,
        /** Media volume from 0 to 1. */
        val volume: Double? = null,
        val headphones: Boolean? = null,
    )

    /** The next alarm the clock app has set, in epoch milliseconds (Android). */
    @Serializable
    data class Alarm(val next: Long? = null)

    @Serializable
    data class Dnd(val on: Boolean)

    @Serializable
    data class Device(
        /** android or ios. */
        val platform: String,
        val model: String,
        val os: String,
        val osVersion: String,
        val uptimeMs: Long? = null,
        val brightness: Double? = null,
    )

    /** Only the parts the widget asked for. */
    fun only(uses: Collection<String>) = SystemInfo(
        battery = battery.takeIf { "battery" in uses },
        storage = storage.takeIf { "storage" in uses },
        memory = memory.takeIf { "memory" in uses },
        network = network.takeIf { "network" in uses },
        power = power.takeIf { "power" in uses || "battery" in uses },
        audio = audio.takeIf { "audio" in uses },
        alarm = alarm.takeIf { "alarm" in uses },
        dnd = dnd.takeIf { "dnd" in uses },
        device = device.takeIf { "device" in uses },
    )

    companion object {
        /** Every capability a widget may list in uses, with where it works. */
        val capabilities: Map<String, String> = linkedMapOf(
            "battery" to "Battery level, charging and saver. Android and iOS.",
            "storage" to "Free and total storage. Android and iOS.",
            "memory" to "Memory in use. Android; iOS gives only the total.",
            "network" to "Connected, Wi-Fi or mobile data, metered, VPN. Android and iOS.",
            "power" to "Power saver and heat. Android and iOS.",
            "audio" to "Ringer mode and media volume. Android only.",
            "alarm" to "The next alarm. Android only.",
            "dnd" to "Do Not Disturb. Android only.",
            "device" to "Model, OS version and uptime. Android and iOS.",
            "weather" to "Weather the host app keeps for its location. Android and iOS.",
            "quote" to "A quote of the day from the host app. Android and iOS.",
            "location" to "Reserved: not supplied yet.",
        )
        val androidOnly = setOf("audio", "alarm", "dnd")

        /** Clearly sample values, for previews and checks. */
        val sample = SystemInfo(
            battery = Battery(level = 82, fraction = 0.82, charging = false, temperature = 31.0),
            storage = Storage(128_000_000_000, 41_000_000_000, 87_000_000_000, 0.68),
            memory = Memory(8_000_000_000, 3_100_000_000, 0.61),
            network = Network(connected = true, type = "wifi"),
            power = Power(),
            audio = Audio(ringer = "normal", volume = 0.6),
            alarm = Alarm(null),
            dnd = Dnd(false),
            device = Device("android", "Pixel 9", "Android", "16", 3L * 86_400_000),
        )
    }
}

/** Weather as widgets see it in ctx.weather. */
@Serializable
data class WidgetWeather(val temp: Int, val high: Int, val low: Int, val condition: String, val icon: String, val place: String)

/** The quote of the day as widgets see it in ctx.quote. */
@Serializable
data class WidgetQuote(val text: String, val author: String)
