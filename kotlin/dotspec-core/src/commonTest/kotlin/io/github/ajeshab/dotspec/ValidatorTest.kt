package io.github.ajeshab.dotspec

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValidatorTest {
    private fun spec(root: Node, theme: Theme = Theme()) = DotSpec(size = WidgetSize.SMALL, theme = theme, root = root)

    @Test fun minimalSpecIsValid() {
        assertTrue(DotSpecValidator.validate(spec(ColumnNode(listOf(TextNode("hi"))))).isValid)
    }

    @Test fun lowContrastIsAWarningNotAnError() {
        val r = DotSpecValidator.validate(spec(TextNode("hi"), Theme(bg = "#777777", fg = "#888888")))
        assertTrue(r.isValid)
        assertEquals("contrast", r.warnings.single().code)
    }

    @Test fun parseErrorsAreReported() {
        val r = DotSpecValidator.validate("""{"v":1,"size":"tiny","root":{"type":"text","value":"x"}}""")
        assertFalse(r.isValid)
        assertEquals("parse", r.errors.single().code)
    }

    @Test fun autoFixClampsAndTrims() {
        val broken = spec(
            ColumnNode(
                padding = 99,
                children = List(12) { TextNode("x".repeat(200), maxLines = 9) } ,
            ),
        )
        assertFalse(DotSpecValidator.validate(broken).isValid)
        val fixed = DotSpecAutoFix.fix(broken)
        assertTrue(DotSpecValidator.validate(fixed.spec).isValid, DotSpecValidator.validate(fixed.spec).toString())
        assertTrue(fixed.fixes.any { "padding" in it })
        assertTrue(fixed.fixes.any { "dropped 2 extra children" in it })
    }

    @Test fun autoFixLeavesValidSpecsAlone() {
        val ok = spec(ColumnNode(listOf(TextNode("hi"))))
        val r = DotSpecAutoFix.fix(ok)
        assertEquals(ok, r.spec)
        assertTrue(r.fixes.isEmpty())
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
