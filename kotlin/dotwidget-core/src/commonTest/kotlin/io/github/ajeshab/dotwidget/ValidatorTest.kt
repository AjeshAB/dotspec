package io.github.ajeshab.dotwidget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValidatorTest {
    private fun spec(root: Node, theme: Theme = Theme()) = DotWidgetSpec(size = WidgetSize.SMALL, theme = theme, root = root)

    @Test fun minimalSpecIsValid() {
        assertTrue(DotWidgetValidator.validate(spec(ColumnNode(listOf(TextNode("hi"))))).isValid)
    }

    @Test fun lowContrastIsAWarningNotAnError() {
        val r = DotWidgetValidator.validate(spec(TextNode("hi"), Theme(bg = "#777777", fg = "#888888")))
        assertTrue(r.isValid)
        assertEquals("contrast", r.warnings.single().code)
    }

    @Test fun parseErrorsAreReported() {
        val r = DotWidgetValidator.validate("""{"v":1,"size":"tiny","root":{"type":"text","value":"x"}}""")
        assertFalse(r.isValid)
        assertEquals("parse", r.errors.single().code)
    }

    @Test fun contrastMath() {
        assertEquals(21.0, Colors.contrast(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(0x80FF4D2E, Colors.parseHex("#FF4D2E80"))
    }
}

class IconSetTest {
    @Test fun everyIconHasVectorDataAndAnSfSymbol() {
        assertEquals(Icons.names, IconPaths.icons.keys)
        assertEquals(Icons.names, IconPaths.sfSymbols.keys)
    }
}
