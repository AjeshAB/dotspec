package io.github.ajeshab.dotwidget

import kotlin.math.pow

object Colors {
    private val hex = Regex(Limits.HEX_COLOR)
    private val ref = Regex(Limits.COLOR_REF)

    fun isHex(s: String) = hex.matches(s)
    fun isRef(s: String) = ref.matches(s)

    /** Resolve a colour token or hex to 0xAARRGGBB. Unknown values fall back to theme fg. */
    fun argb(value: String, theme: Theme): Long {
        val hexValue = when (value) {
            "bg" -> theme.bg
            "fg" -> theme.fg
            "accent" -> theme.accent
            "muted" -> theme.muted
            else -> value
        }
        return parseHex(hexValue) ?: parseHex(theme.fg) ?: 0xFFFFFFFF
    }

    /** "#RRGGBB" or "#RRGGBBAA" (CSS order) to 0xAARRGGBB. */
    fun parseHex(s: String): Long? {
        if (!hex.matches(s)) return null
        val rgb = s.substring(1, 7).toLong(16)
        val alpha = if (s.length == 9) s.substring(7, 9).toLong(16) else 0xFF
        return (alpha shl 24) or rgb
    }

    /** WCAG 2 contrast ratio between two opaque colours (alpha ignored). */
    fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
