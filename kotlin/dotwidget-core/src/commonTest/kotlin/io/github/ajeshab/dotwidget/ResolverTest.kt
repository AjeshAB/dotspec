package io.github.ajeshab.dotwidget

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ResolverTest {
    // Friday 18 Dec 2026, 14:05 in Kochi (08:35 UTC).
    private val device = DeviceSnapshot(
        now = Instant.parse("2026-12-18T08:35:00Z"),
        zone = TimeZone.of("Asia/Kolkata"),
        batteryLevel = 82,
        charging = true,
        weather = WeatherSnapshot(29, 31, 24, "Light rain", "rain", "Kochi"),
        quote = QuoteSnapshot("Well begun is half done.", "Aristotle"),
    )

    private val spec = DotWidgetSpec(
        size = WidgetSize.MEDIUM,
        data = mapOf(
            "ny" to CountdownSource(to = "2027-01-01", from = "2026-12-01", label = "New Year"),
            "dxb" to ClockSource(tz = "Asia/Dubai", label = "Dubai"),
        ),
        root = TextNode("x"),
    )
    private val r = BindingResolver(spec, device)

    @Test fun time() {
        assertEquals("14:05", r.text("{{time.hm}}"))
        assertEquals("2:05 PM", r.text("{{time.hm12}} {{time.ampm}}"))
    }

    @Test fun date() {
        assertEquals("Friday 18 December 2026", r.text("{{date.weekday}} {{date.day}} {{date.month}} {{date.year}}"))
        assertEquals("വെള്ളി ഡിസംബർ", r.text("{{date.weekday_ml}} {{date.month_ml}}"))
        assertEquals("शुक्रवार", r.text("{{date.weekday_hi}}"))
        assertEquals("வெள்ளி", r.text("{{date.weekday_ta}}"))
        assertEquals("352", r.text("{{date.day_of_year}}"))
        assertEquals("12-18", r.text("{{date.month_num}}-{{date.day2}}"))
    }

    @Test fun progress() {
        val year = r.fraction("{{date.year_progress}}")
        assertTrue(year > 0.96f && year < 0.97f, "year progress $year")
        assertEquals(845f / 1440f, r.fraction("{{date.day_progress}}"), 0.0001f)
        assertEquals(0.5f, r.fraction("0.5"))
        assertEquals(1f, r.fraction("3"))
    }

    @Test fun countdown() {
        assertEquals("14 days to New Year", r.text("{{ny.days}} days to {{ny.label}}"))
        assertEquals("2", r.text("{{ny.weeks}}"))
        assertEquals("1 Jan", r.text("{{ny.date}}"))
        // 17 of 31 days have passed.
        assertEquals(17f / 31f, r.fraction("{{ny.progress}}"), 0.0001f)
    }

    @Test fun worldClock() {
        assertEquals("Dubai 12:35", r.text("{{dxb.label}} {{dxb.hm}}"))
    }

    @Test fun deviceData() {
        assertEquals("82% Charging", r.text("{{battery.level}}% {{battery.state}}"))
        assertEquals(0.82f, r.fraction("{{battery.fraction}}"), 0.0001f)
        assertEquals("29° Light rain, Kochi", r.text("{{weather.temp}}° {{weather.condition}}, {{weather.place}}"))
        assertEquals("rain", r.icon("{{weather.icon}}"))
        assertEquals("heart", r.icon("heart"))
    }

    @Test fun missingDeviceDataShowsPlaceholders() {
        val bare = BindingResolver(spec, device.copy(batteryLevel = null, weather = null))
        assertEquals("--% --°", bare.text("{{battery.level}}% {{weather.temp}}°"))
    }

    @Test fun clockText() {
        val c = ClockText.of("It's {{time.hm}} on {{date.weekday}}", spec, r)!!
        assertEquals("'It''s 'HH:mm' on Friday'", c.pattern)
        assertNull(c.timeZone)
        assertEquals("Asia/Dubai", ClockText.of("{{dxb.hm}}", spec, r)!!.timeZone)
        assertNull(ClockText.of("{{date.day}}", spec, r), "no clock binding")
        assertNull(ClockText.of("{{time.hm}} {{dxb.hm}}", spec, r), "two zones")
    }

    @Test fun templates() {
        assertEquals(
            listOf(Segment.Ref(Binding("a", "b")), Segment.Literal(" x ")),
            Templates.parse("{{ a.b }} x "),
        )
        assertFailsWith<Templates.ParseError> { Templates.parse("{{a.b} }") }
        assertEquals(Binding("battery", "fraction"), Templates.singleBinding(" {{battery.fraction}} "))
        assertNull(Templates.singleBinding("{{a.b}} x"))
    }

    @Test fun volatilities() {
        val s = spec.copy(root = ColumnNode(listOf(TextNode("{{time.hm}}"), ProgressNode("{{battery.fraction}}"))))
        assertEquals(setOf(Volatility.CLOCK, Volatility.BATTERY), s.volatilities())
    }
}
