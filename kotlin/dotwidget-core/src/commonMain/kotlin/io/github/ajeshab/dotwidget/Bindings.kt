package io.github.ajeshab.dotwidget

/** What a binding produces. */
enum class BindingKind {
    /** Text to show. */
    TEXT,
    /** A fraction from 0 to 1, for progress nodes. Also printable as text. */
    NUMBER,
    /** An icon name from [Icons]. */
    ICON,
}

/**
 * How often a binding's value changes. Renderers use this to pick a refresh strategy:
 * CLOCK values are drawn by system clock views and never spend refresh budget.
 */
enum class Volatility { STATIC, CLOCK, MINUTE, DAILY, BATTERY, NETWORK }

data class BindingDef(
    val field: String,
    val kind: BindingKind,
    val volatility: Volatility,
    val example: String,
    /** For CLOCK bindings: the android.text.format.DateFormat / ICU pattern that draws it. */
    val clockPattern: String? = null,
)

/** A binding found in a text template, e.g. {{onam.days}} -> Binding("onam", "days"). */
data class Binding(val namespace: String, val field: String) {
    override fun toString() = "{{$namespace.$field}}"
}

sealed interface Segment {
    data class Literal(val text: String) : Segment
    data class Ref(val binding: Binding) : Segment
}

object Bindings {
    /** Namespaces that always exist. Data source keys may not reuse them. */
    val globals: Map<String, List<BindingDef>> = mapOf(
        "time" to listOf(
            BindingDef("hm", BindingKind.TEXT, Volatility.CLOCK, "14:05", "HH:mm"),
            BindingDef("hm12", BindingKind.TEXT, Volatility.CLOCK, "2:05", "h:mm"),
            BindingDef("ampm", BindingKind.TEXT, Volatility.CLOCK, "PM", "a"),
            BindingDef("hour", BindingKind.TEXT, Volatility.CLOCK, "14", "HH"),
            BindingDef("hour12", BindingKind.TEXT, Volatility.CLOCK, "2", "h"),
            BindingDef("minute", BindingKind.TEXT, Volatility.CLOCK, "05", "mm"),
        ),
        "date" to listOf(
            BindingDef("day", BindingKind.TEXT, Volatility.DAILY, "18"),
            BindingDef("day2", BindingKind.TEXT, Volatility.DAILY, "08"),
            BindingDef("weekday", BindingKind.TEXT, Volatility.DAILY, "Friday"),
            BindingDef("weekday_short", BindingKind.TEXT, Volatility.DAILY, "Fri"),
            BindingDef("month", BindingKind.TEXT, Volatility.DAILY, "December"),
            BindingDef("month_short", BindingKind.TEXT, Volatility.DAILY, "Dec"),
            BindingDef("month_num", BindingKind.TEXT, Volatility.DAILY, "12"),
            BindingDef("year", BindingKind.TEXT, Volatility.DAILY, "2026"),
            BindingDef("weekday_ml", BindingKind.TEXT, Volatility.DAILY, "വെള്ളി"),
            BindingDef("month_ml", BindingKind.TEXT, Volatility.DAILY, "ഡിസംബർ"),
            BindingDef("weekday_hi", BindingKind.TEXT, Volatility.DAILY, "शुक्रवार"),
            BindingDef("month_hi", BindingKind.TEXT, Volatility.DAILY, "दिसंबर"),
            BindingDef("weekday_ta", BindingKind.TEXT, Volatility.DAILY, "வெள்ளி"),
            BindingDef("month_ta", BindingKind.TEXT, Volatility.DAILY, "டிசம்பர்"),
            BindingDef("day_of_year", BindingKind.TEXT, Volatility.DAILY, "352"),
            BindingDef("year_progress", BindingKind.NUMBER, Volatility.DAILY, "0.96"),
            BindingDef("year_progress_pct", BindingKind.TEXT, Volatility.DAILY, "96"),
            BindingDef("month_progress", BindingKind.NUMBER, Volatility.DAILY, "0.58"),
            BindingDef("day_progress", BindingKind.NUMBER, Volatility.MINUTE, "0.59"),
            BindingDef("day_progress_pct", BindingKind.TEXT, Volatility.MINUTE, "59"),
        ),
        "battery" to listOf(
            BindingDef("level", BindingKind.TEXT, Volatility.BATTERY, "82"),
            BindingDef("fraction", BindingKind.NUMBER, Volatility.BATTERY, "0.82"),
            BindingDef("state", BindingKind.TEXT, Volatility.BATTERY, "Charging"),
        ),
        "weather" to listOf(
            BindingDef("temp", BindingKind.TEXT, Volatility.NETWORK, "29"),
            BindingDef("high", BindingKind.TEXT, Volatility.NETWORK, "31"),
            BindingDef("low", BindingKind.TEXT, Volatility.NETWORK, "24"),
            BindingDef("condition", BindingKind.TEXT, Volatility.NETWORK, "Light rain"),
            BindingDef("place", BindingKind.TEXT, Volatility.NETWORK, "Kochi"),
            BindingDef("icon", BindingKind.ICON, Volatility.NETWORK, "rain"),
        ),
        "quote" to listOf(
            BindingDef("text", BindingKind.TEXT, Volatility.NETWORK, "Well begun is half done."),
            BindingDef("author", BindingKind.TEXT, Volatility.NETWORK, "Aristotle"),
        ),
    )

    private val countdownFields = listOf(
        BindingDef("days", BindingKind.TEXT, Volatility.DAILY, "251"),
        BindingDef("weeks", BindingKind.TEXT, Volatility.DAILY, "35"),
        BindingDef("label", BindingKind.TEXT, Volatility.STATIC, "Onam"),
        BindingDef("date", BindingKind.TEXT, Volatility.STATIC, "26 Aug"),
        BindingDef("progress", BindingKind.NUMBER, Volatility.DAILY, "0.31"),
        BindingDef("progress_pct", BindingKind.TEXT, Volatility.DAILY, "31"),
    )

    private val clockFields = listOf(
        BindingDef("hm", BindingKind.TEXT, Volatility.CLOCK, "18:35", "HH:mm"),
        BindingDef("hm12", BindingKind.TEXT, Volatility.CLOCK, "6:35", "h:mm"),
        BindingDef("ampm", BindingKind.TEXT, Volatility.CLOCK, "PM", "a"),
        BindingDef("weekday_short", BindingKind.TEXT, Volatility.DAILY, "Fri"),
        BindingDef("label", BindingKind.TEXT, Volatility.STATIC, "Dubai"),
    )

    fun fieldsFor(source: DataSource): List<BindingDef> = when (source) {
        is CountdownSource -> countdownFields
        is ClockSource -> clockFields
    }

    /** Look up a binding in the context of one spec (globals plus its data sources). */
    fun lookup(spec: DotWidgetSpec, binding: Binding): BindingDef? {
        globals[binding.namespace]?.let { defs -> return defs.firstOrNull { it.field == binding.field } }
        val source = spec.data[binding.namespace] ?: return null
        return fieldsFor(source).firstOrNull { it.field == binding.field }
    }

    /** Every binding a spec may use, as "ns.field" strings (for docs or a generation prompt). */
    fun available(spec: DotWidgetSpec): List<String> =
        globals.flatMap { (ns, defs) -> defs.map { "$ns.${it.field}" } } +
            spec.data.flatMap { (key, src) -> fieldsFor(src).map { "$key.${it.field}" } }
}

object Templates {
    private val bindingRegex = Regex("""\{\{\s*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)\s*\}\}""")

    class ParseError(message: String) : Exception(message)

    /** Split "{{onam.days}} days to Onam" into literal and binding segments. */
    fun parse(template: String): List<Segment> {
        val out = mutableListOf<Segment>()
        var last = 0
        for (m in bindingRegex.findAll(template)) {
            if (m.range.first > last) out += literal(template.substring(last, m.range.first))
            out += Segment.Ref(Binding(m.groupValues[1], m.groupValues[2]))
            last = m.range.last + 1
        }
        if (last < template.length) out += literal(template.substring(last))
        return out
    }

    private fun literal(text: String): Segment.Literal {
        if ("{{" in text || "}}" in text) throw ParseError("Malformed binding near \"${text.take(24)}\". Use {{namespace.field}}.")
        return Segment.Literal(text)
    }

    fun bindingsIn(template: String): List<Binding> =
        bindingRegex.findAll(template).map { Binding(it.groupValues[1], it.groupValues[2]) }.toList()

    /** True when the string is exactly one binding, e.g. "{{battery.fraction}}". */
    fun singleBinding(value: String): Binding? {
        val m = bindingRegex.matchEntire(value.trim()) ?: return null
        return Binding(m.groupValues[1], m.groupValues[2])
    }
}
