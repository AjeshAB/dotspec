package io.github.ajeshab.dotwidget

/**
 * A text node that shows a live time. Renderers draw it with a system clock view
 * (Android TextClock, SwiftUI dynamic date text) so it ticks without spending refresh budget.
 *
 * [pattern] uses the android.text.format.DateFormat / ICU syntax: time letters such as HH:mm,
 * and literal text in single quotes. Non-clock bindings in the same text are resolved now
 * and baked in as literals.
 */
data class ClockText(
    val pattern: String,
    /** IANA zone id, or null for the device zone. */
    val timeZone: String?,
    /** Same text split into parts, for renderers that compose it (SwiftUI). */
    val parts: List<Part>,
) {
    sealed interface Part {
        data class Fixed(val text: String) : Part
        data class Time(val pattern: String) : Part
    }

    companion object {
        /**
         * Returns null when the text has no clock binding, or mixes clocks from different
         * time zones (renderers then draw it as plain text refreshed on schedule).
         */
        fun of(template: String, spec: DotWidgetSpec, resolver: BindingResolver): ClockText? {
            val segments = runCatching { Templates.parse(template) }.getOrNull() ?: return null
            val zones = mutableSetOf<String?>()
            var hasClock = false
            val parts = mutableListOf<Part>()
            for (seg in segments) {
                when (seg) {
                    is Segment.Literal -> parts += Part.Fixed(seg.text)
                    is Segment.Ref -> {
                        val def = Bindings.lookup(spec, seg.binding)
                        if (def?.volatility == Volatility.CLOCK && def.clockPattern != null) {
                            hasClock = true
                            zones += (spec.data[seg.binding.namespace] as? ClockSource)?.tz
                            parts += Part.Time(def.clockPattern)
                        } else {
                            parts += Part.Fixed(resolver.value(seg.binding) ?: "")
                        }
                    }
                }
            }
            if (!hasClock || zones.size > 1) return null
            // Merge neighbouring fixed parts: two quoted runs side by side ('a''b') would read as a quote mark.
            val merged = mutableListOf<Part>()
            for (p in parts) {
                val last = merged.lastOrNull()
                if (p is Part.Fixed && last is Part.Fixed) merged[merged.size - 1] = Part.Fixed(last.text + p.text)
                else if (!(p is Part.Fixed && p.text.isEmpty())) merged += p
            }
            val pattern = merged.joinToString("") {
                when (it) {
                    is Part.Fixed -> quote(it.text)
                    is Part.Time -> it.pattern
                }
            }
            return ClockText(pattern, zones.single(), merged)
        }

        private fun quote(s: String): String = if (s.isEmpty()) "" else "'" + s.replace("'", "''") + "'"
    }
}

/** Which refresh triggers a spec needs. Renderers schedule updates from this. */
fun DotWidgetSpec.volatilities(): Set<Volatility> {
    val out = mutableSetOf<Volatility>()
    fun scan(template: String) {
        Templates.bindingsIn(template).forEach { b -> Bindings.lookup(this, b)?.let { out += it.volatility } }
    }
    root.walk { node, _ ->
        when (node) {
            is TextNode -> scan(node.value)
            is IconNode -> scan(node.name)
            is ProgressNode -> scan(node.value)
            is GridNode -> node.progress?.let { scan(it) }
            // Dot-matrix text is drawn, not a system clock view, so a time in it needs a redraw every minute.
            is DotMatrixNode -> Templates.bindingsIn(node.value).forEach { b ->
                Bindings.lookup(this, b)?.let { out += if (it.volatility == Volatility.CLOCK) Volatility.MINUTE else it.volatility }
            }
            // Analog clocks tick on their own on Android; on iOS a CLOCK spec gets a timeline entry per minute.
            is ClockNode -> out += Volatility.CLOCK
            else -> Unit
        }
    }
    return out
}
