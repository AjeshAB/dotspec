package io.github.ajeshab.dotwidget

import io.github.ajeshab.dotwidget.js.SystemInfo
import io.github.ajeshab.dotwidget.js.WidgetInfo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How a widget works in one place: inside the host app, or on the home screen. */
@Serializable
enum class SupportLevel {
    /** Works as designed. */
    @SerialName("live") LIVE,
    /** A game that moves one step per tap instead of in real time. */
    @SerialName("turns") TURNS,
}

/** What one platform can do with a widget. full is false when some part of it does nothing there. */
@Serializable
data class PlatformSupport(
    val full: Boolean,
    val app: SupportLevel,
    val home: SupportLevel,
    val notes: List<String> = emptyList(),
)

/** Where a widget works. Hosts show it as badges and filter on it. */
@Serializable
data class Support(val android: PlatformSupport, val ios: PlatformSupport) {
    companion object {
        /** From a drawn tree alone. */
        fun of(spec: DotWidgetSpec): Support = of(null, listOf(spec))

        /**
         * From a widget's own description and one or more of its drawn trees. A widget that
         * ticks in the app moves one step per tap on home screens; Android-only phone data
         * leaves it part-working on iPhone.
         */
        fun of(info: WidgetInfo?, trees: List<DotWidgetSpec>): Support {
            val taps = mutableListOf<Pair<TapAction, Boolean>>() // action, on a container (not the widget)
            trees.forEach { spec ->
                spec.tap?.let { taps += it to false }
                spec.root.walk { n, _ -> if (n is ContainerNode) n.tap?.let { taps += it to true } }
            }
            val ticks = (info?.tick ?: 0) > 0
            val home = if (ticks) SupportLevel.TURNS else SupportLevel.LIVE
            val aNotes = mutableListOf<String>()
            val iNotes = mutableListOf<String>()
            var aFull = true
            var iFull = true
            if (ticks) { aNotes += "Home screen game moves one step per tap"; iNotes += "Home screen game moves one step per tap" }
            taps.filter { it.first.kind == TapKind.APP }.forEach { (t, _) ->
                if (t.android == null) { aFull = false; aNotes += "Opens an app only on iPhone" }
                if (t.ios == null) { iFull = false; iNotes += "Opens an app only on Android" }
            }
            if (taps.any { it.first.kind == TapKind.ACTION }) iNotes += "Buttons on the home screen need iOS 17 or later"
            if (trees.any { it.size == WidgetSize.SMALL } && taps.any { it.second }) {
                iNotes += "Small iPhone widgets use one tap action for the whole widget"
            }
            val androidOnly = info?.uses.orEmpty().filter { it in SystemInfo.androidOnly }
            if (androidOnly.isNotEmpty()) {
                iFull = false
                iNotes += "No ${androidOnly.joinToString(", ") { label(it) }} on iPhone"
            }
            return Support(
                android = PlatformSupport(aFull, SupportLevel.LIVE, home, aNotes.distinct()),
                ios = PlatformSupport(iFull, SupportLevel.LIVE, home, iNotes.distinct()),
            )
        }

        private fun label(capability: String) = when (capability) {
            "audio" -> "ringer mode"
            "alarm" -> "next alarm"
            "dnd" -> "Do Not Disturb"
            else -> capability
        }
    }
}
