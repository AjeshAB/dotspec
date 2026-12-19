package io.github.ajeshab.dotspec

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How a widget works in one place: inside the host app, or on the home screen. */
@Serializable
enum class SupportLevel {
    /** Works as designed. */
    @SerialName("live") LIVE,
    /** A game played one move per button tap instead of in real time. */
    @SerialName("turns") TURNS,
    /** A picture of an html page, taken by the host app; tapping opens the live page. */
    @SerialName("snapshot") SNAPSHOT,
}

/** What one platform can do with a widget. full is false when some part of it does nothing there. */
@Serializable
data class PlatformSupport(
    val full: Boolean,
    val app: SupportLevel,
    val home: SupportLevel,
    val notes: List<String> = emptyList(),
)

/** Where a widget works, worked out from its spec alone. Hosts show it as badges and filter on it. */
@Serializable
data class Support(val android: PlatformSupport, val ios: PlatformSupport) {
    companion object {
        fun of(spec: DotSpec): Support {
            var game = false
            var html = false
            val taps = mutableListOf<Pair<TapAction, Boolean>>() // action, on a container (not the widget)
            spec.tap?.let { taps += it to false }
            spec.root.walk { n, _ ->
                if (n is GameNode) game = true
                if (n is HtmlNode) html = true
                if (n is ContainerNode) n.tap?.let { taps += it to true }
            }
            val home = when {
                html -> SupportLevel.SNAPSHOT
                game -> SupportLevel.TURNS
                else -> SupportLevel.LIVE
            }
            val aNotes = mutableListOf<String>()
            val iNotes = mutableListOf<String>()
            var aFull = true
            var iFull = true
            if (html) { aNotes += "Home screen shows a picture of the page"; iNotes += "Home screen shows a picture of the page" }
            if (game) { aNotes += "Home screen game moves one step per tap"; iNotes += "Home screen game moves one step per tap (iOS 17 or later)" }
            taps.filter { it.first.kind == TapKind.APP }.forEach { (t, _) ->
                if (t.android == null) { aFull = false; aNotes += "Opens an app only on iPhone" }
                if (t.ios == null) { iFull = false; iNotes += "Opens an app only on Android" }
            }
            if (spec.size == WidgetSize.SMALL && taps.any { it.second }) {
                iNotes += "Small iPhone widgets use one tap action for the whole widget"
            }
            return Support(
                android = PlatformSupport(aFull, SupportLevel.LIVE, home, aNotes.distinct()),
                ios = PlatformSupport(iFull, SupportLevel.LIVE, home, iNotes.distinct()),
            )
        }
    }
}
