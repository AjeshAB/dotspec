package io.github.ajeshab.dotwidget

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class WeatherSnapshot(
    val tempC: Int,
    val highC: Int,
    val lowC: Int,
    val condition: String,
    /** One of the weather names in [Icons]: sun, moon, cloud, rain, snow, bolt. */
    val icon: String,
    val place: String,
)

data class QuoteSnapshot(val text: String, val author: String)

/** Everything a renderer knows about the device at render time. */
@OptIn(ExperimentalTime::class)
data class DeviceSnapshot(
    val now: Instant,
    val zone: TimeZone,
    val batteryLevel: Int? = null,
    val charging: Boolean = false,
    val weather: WeatherSnapshot? = null,
    val quote: QuoteSnapshot? = null,
)

/**
 * Resolves bindings for one spec at one moment. Used by every renderer so all three
 * platforms print exactly the same values.
 */
@OptIn(ExperimentalTime::class)
class BindingResolver(private val spec: DotWidgetSpec, private val device: DeviceSnapshot) {
    private val local: LocalDateTime = device.now.toLocalDateTime(device.zone)
    private val today: LocalDate = local.date

    /** Resolve a whole template to display text. Unknown bindings print as an empty string. */
    fun text(template: String): String {
        val segments = try {
            Templates.parse(template)
        } catch (_: Templates.ParseError) {
            return template
        }
        return segments.joinToString("") { seg ->
            when (seg) {
                is Segment.Literal -> seg.text
                is Segment.Ref -> value(seg.binding) ?: ""
            }
        }
    }

    /** A progress value: a literal number or a single numeric binding, clamped to 0..1. */
    fun fraction(value: String): Float {
        val literal = value.trim().toFloatOrNull()
        val raw = literal ?: Templates.singleBinding(value)?.let { number(it) } ?: 0f
        return raw.coerceIn(0f, 1f)
    }

    /** An icon name: a literal from [Icons] or {{weather.icon}}. */
    fun icon(name: String): String {
        val binding = Templates.singleBinding(name) ?: return name
        return value(binding) ?: "cloud"
    }

    fun number(binding: Binding): Float? = when (binding.namespace) {
        "date" -> when (binding.field) {
            "year_progress" -> yearProgress()
            "month_progress" -> monthProgress()
            "day_progress" -> dayProgress()
            else -> null
        }
        "battery" -> if (binding.field == "fraction") device.batteryLevel?.let { it / 100f } else null
        else -> when (val src = spec.data[binding.namespace]) {
            is CountdownSource -> if (binding.field == "progress") countdownProgress(src) else null
            else -> null
        }
    }

    fun value(binding: Binding): String? {
        val f = binding.field
        return when (binding.namespace) {
            "time" -> timeField(local, f)
            "date" -> dateField(f)
            "battery" -> when (f) {
                "level" -> device.batteryLevel?.toString() ?: "--"
                "fraction" -> number(binding)?.let { fmt2(it) }
                "state" -> if (device.charging) "Charging" else ""
                else -> null
            }
            "weather" -> device.weather.let { w ->
                when (f) {
                    "temp" -> w?.tempC?.toString() ?: "--"
                    "high" -> w?.highC?.toString() ?: "--"
                    "low" -> w?.lowC?.toString() ?: "--"
                    "condition" -> w?.condition ?: ""
                    "place" -> w?.place ?: ""
                    "icon" -> w?.icon ?: "cloud"
                    else -> null
                }
            }
            "quote" -> when (f) {
                "text" -> device.quote?.text ?: ""
                "author" -> device.quote?.author ?: ""
                else -> null
            }
            else -> when (val src = spec.data[binding.namespace]) {
                is CountdownSource -> countdownField(src, f)
                is ClockSource -> clockField(src, f)
                null -> null
            }
        }
    }

    /**
     * Hour (0 to 23) and minute now, for analog clocks. [zone] names a clock data source;
     * null, or a source with an unknown time zone, uses the device's own zone.
     */
    fun hourMinute(zone: String? = null): Pair<Int, Int> {
        val tz = (zone?.let { spec.data[it] } as? ClockSource)?.let { runCatching { TimeZone.of(it.tz) }.getOrNull() }
        val t = if (tz == null) local else device.now.toLocalDateTime(tz)
        return t.hour to t.minute
    }

    private fun timeField(t: LocalDateTime, f: String): String? = when (f) {
        "hm" -> "${pad2(t.hour)}:${pad2(t.minute)}"
        "hm12" -> "${hour12(t.hour)}:${pad2(t.minute)}"
        "ampm" -> if (t.hour < 12) "AM" else "PM"
        "hour" -> pad2(t.hour)
        "hour12" -> hour12(t.hour).toString()
        "minute" -> pad2(t.minute)
        else -> null
    }

    private fun dateField(f: String): String? {
        val wd = today.dayOfWeek.isoDayNumber - 1
        val mo = today.month.number - 1
        return when (f) {
            "day" -> today.day.toString()
            "day2" -> pad2(today.day)
            "weekday" -> LocaleNames.weekdayEn[wd]
            "weekday_short" -> LocaleNames.weekdayEn[wd].take(3)
            "month" -> LocaleNames.monthEn[mo]
            "month_short" -> LocaleNames.monthEn[mo].take(3)
            "month_num" -> pad2(mo + 1)
            "year" -> today.year.toString()
            "weekday_ml" -> LocaleNames.weekdayMl[wd]
            "month_ml" -> LocaleNames.monthMl[mo]
            "weekday_hi" -> LocaleNames.weekdayHi[wd]
            "month_hi" -> LocaleNames.monthHi[mo]
            "weekday_ta" -> LocaleNames.weekdayTa[wd]
            "month_ta" -> LocaleNames.monthTa[mo]
            "day_of_year" -> today.dayOfYear.toString()
            "year_progress" -> fmt2(yearProgress())
            "year_progress_pct" -> pct(yearProgress())
            "month_progress" -> fmt2(monthProgress())
            "day_progress" -> fmt2(dayProgress())
            "day_progress_pct" -> pct(dayProgress())
            else -> null
        }
    }

    private fun countdownField(src: CountdownSource, f: String): String? {
        val target = parseDate(src.to)
        val days = target?.let { today.daysUntil(it).coerceAtLeast(0) }
        return when (f) {
            "days" -> days?.toString() ?: "--"
            "weeks" -> days?.let { (it / 7).toString() } ?: "--"
            "label" -> src.label ?: ""
            "date" -> target?.let { "${it.day} ${LocaleNames.monthEn[it.month.number - 1].take(3)}" } ?: ""
            "progress" -> fmt2(countdownProgress(src))
            "progress_pct" -> pct(countdownProgress(src))
            else -> null
        }
    }

    private fun clockField(src: ClockSource, f: String): String? {
        val zone = runCatching { TimeZone.of(src.tz) }.getOrNull() ?: return "--"
        val t = device.now.toLocalDateTime(zone)
        return when (f) {
            "weekday_short" -> LocaleNames.weekdayEn[t.date.dayOfWeek.isoDayNumber - 1].take(3)
            "label" -> src.label ?: src.tz.substringAfterLast('/').replace('_', ' ')
            else -> timeField(t, f)
        }
    }

    private fun countdownProgress(src: CountdownSource): Float {
        val from = src.from?.let(::parseDate) ?: return 0f
        val to = parseDate(src.to) ?: return 0f
        val total = from.daysUntil(to)
        if (total <= 0) return 1f
        return (from.daysUntil(today).toFloat() / total).coerceIn(0f, 1f)
    }

    private fun yearProgress(): Float {
        val start = LocalDate(today.year, 1, 1)
        val days = start.daysUntil(start.plus(1, DateTimeUnit.YEAR))
        return (today.dayOfYear - 1 + minuteOfDay() / 1440f) / days
    }

    private fun monthProgress(): Float {
        val first = LocalDate(today.year, today.month, 1)
        val days = first.daysUntil(first.plus(1, DateTimeUnit.MONTH))
        return (today.day - 1 + minuteOfDay() / 1440f) / days
    }

    private fun dayProgress(): Float = minuteOfDay() / 1440f

    private fun minuteOfDay() = local.hour * 60 + local.minute

    companion object {
        fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
        internal fun pad2(n: Int) = if (n < 10) "0$n" else n.toString()
        internal fun hour12(h: Int) = when (val x = h % 12) { 0 -> 12; else -> x }
        internal fun fmt2(f: Float) = ((f * 100).roundToInt() / 100.0).toString()
        internal fun pct(f: Float) = (f * 100).toInt().coerceIn(0, 100).toString()

        /** The last day of [date]'s month; handy for renderers that schedule refreshes. */
        fun endOfMonth(date: LocalDate): LocalDate =
            LocalDate(date.year, date.month, 1).plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
    }
}
