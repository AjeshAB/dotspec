package io.github.ajeshab.dotspec

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class V2Test {
    private fun spec(root: Node, v: Int = 2) = DotSpec(v = v, size = WidgetSize.SMALL, root = root)

    @Test fun v1SpecsStayValid() {
        val r = DotSpecValidator.validate(spec(ColumnNode(listOf(TextNode("hi"))), v = 1))
        assertTrue(r.isValid, r.toString())
    }

    @Test fun v2FeaturesNeedVersion2() {
        val root = ColumnNode(
            listOf(TextNode("hi", weight = FontWeightToken.BOLD), ChartNode(values = listOf(1.0, 2.0))),
            pill = true,
        )
        val v1 = DotSpecValidator.validate(spec(root, v = 1))
        assertEquals(3, v1.errors.count { it.code == "version" }, v1.toString())
        assertTrue(DotSpecValidator.validate(spec(root, v = 2)).isValid)
    }

    @Test fun autoFixMovesV1UpWhenItUsesV2() {
        val r = DotSpecAutoFix.fix(spec(ColumnNode(listOf(IconNode("play"))), v = 1))
        assertEquals(2, r.spec.v)
        assertTrue("$.v set to 2" in r.fixes)
        assertTrue(DotSpecValidator.validate(r.spec).isValid)
    }

    @Test fun autoFixPicksTheLowestVersionForUnknownOnes() {
        assertEquals(1, DotSpecAutoFix.fix(spec(ColumnNode(listOf(TextNode("hi"))), v = 7)).spec.v)
        assertEquals(2, DotSpecAutoFix.fix(spec(ColumnNode(listOf(GridNode(rows = 2, cols = 2))), v = 7)).spec.v)
    }

    @Test fun v2AllowsFortyNodes() {
        val root = ColumnNode(List(9) { RowNode(List(3) { TextNode("x") }) })
        assertFalse(DotSpecValidator.validate(spec(root, v = 1)).isValid)
        assertTrue(DotSpecValidator.validate(spec(root, v = 2)).isValid)
    }

    @Test fun autoFixClampsV2Nodes() {
        val broken = spec(
            ColumnNode(
                listOf(
                    ChartNode(values = List(40) { it.toDouble() - 1 }, height = 999, highlight = 35),
                    GridNode(rows = 20, cols = 3, values = List(80) { 2.0 }),
                    DotMatrixNode("x".repeat(60), dot = 40),
                ),
                gradient = Gradient(listOf("fg", "accent"), angle = 400),
                borderWidth = 9,
            ),
        )
        assertFalse(DotSpecValidator.validate(broken).isValid)
        val fixed = DotSpecAutoFix.fix(broken)
        assertTrue(DotSpecValidator.validate(fixed.spec).isValid, DotSpecValidator.validate(fixed.spec).toString())
    }

    @Test fun dotMatrixLayout() {
        val b = DotMatrixFont.layout("1:2")
        assertEquals(5 + 1 + 1 + 1 + 5, b.cols)
        assertTrue(b.lit[2][6]) // colon's upper dot
        assertEquals(Pair(4 * 12 + 11, 4 * 7 + 6), DotMatrixFont.sizeDp(12, 4, 1))
        assertTrue(DotMatrixFont.supports('a'))
        assertFalse(DotMatrixFont.supports('@'))
    }

    @Test fun geometry() {
        val bars = Geometry.bars(listOf(1.0, 2.0), null, 21f, 10f, 1f)
        assertEquals(10f, bars[0].w)
        assertEquals(5f, bars[0].h)
        assertEquals(11f, bars[1].x)
        assertEquals(0f, bars[1].y)
        val (h, m) = Geometry.handAngles(15, 30)
        assertEquals(105f, h)
        assertEquals(180f, m)
        val levels = Geometry.gridLevels(GridNode(rows = 2, cols = 5, progress = "0.3"), null)
        assertEquals(listOf(1f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), levels)
    }

    @Test fun hourMinuteForAZone() {
        val s = DotSpec(
            v = 2, size = WidgetSize.SMALL, root = ClockNode(zone = "dubai"),
            data = mapOf("dubai" to ClockSource("Asia/Dubai"), "bad" to ClockSource("Nowhere/Here")),
        )
        @OptIn(kotlin.time.ExperimentalTime::class)
        val device = DeviceSnapshot(kotlin.time.Instant.parse("2026-12-18T08:35:00Z"), kotlinx.datetime.TimeZone.of("Asia/Kolkata"))
        val r = BindingResolver(s, device)
        assertEquals(12 to 35, r.hourMinute("dubai"))
        assertEquals(14 to 5, r.hourMinute(null))
        assertEquals(14 to 5, r.hourMinute("bad"))
    }

    @Test fun volatilitiesOfNewNodes() {
        val s = spec(ColumnNode(listOf(DotMatrixNode("{{time.hm}}"), ClockNode())))
        assertEquals(setOf(Volatility.MINUTE, Volatility.CLOCK), s.volatilities())
    }
}
