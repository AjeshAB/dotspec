package io.github.ajeshab.dotspec

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class V3ApiTest {
    private val samples = File(System.getProperty("dotspec.samples"))
    private fun text(name: String) = File(samples, name).readText()
    private fun spec(name: String) = (DotSpecJson.parse(text(name)) as DotSpecJson.ParseResult.Ok).spec

    @Test fun editsChangeOneValueAndValidate() {
        val r = DotSpecEdits.apply(text("32-large-rules-snake.json"), listOf(
            DotSpecEdits.set("$.root.children[1].rules.lives", 3),
            DotSpecEdits.add("$.root.children[1].rules.when", mapOf("value" to "score", "at" to 10, "speed" to 7)),
            DotSpecEdits.set("$.theme.accent", "#34C759"),
        ))
        assertTrue(r.ok, r.issues.toString())
        val s = (DotSpecJson.parse(r.json!!) as DotSpecJson.ParseResult.Ok).spec
        val rules = Games.find(s)!!.rules!!
        assertEquals(3, rules.lives)
        assertEquals(2, rules.whenRules.size)
        assertEquals("#34C759", s.theme.accent)
    }

    @Test fun editsReportBadPathsAndBadValues() {
        val bad = DotSpecEdits.apply(text("32-large-rules-snake.json"), """{"ops":[{"op":"remove","path":"$.root.children[9]"}]}""")
        assertFalse(bad.ok)
        assertEquals("edit", bad.issues.single().code)
        val invalid = DotSpecEdits.apply(text("32-large-rules-snake.json"), listOf(DotSpecEdits.set("$.root.children[1].rules.lives", 50)))
        assertNotNull(invalid.json)
        assertTrue(invalid.issues.any { it.code == "range" && it.path == "$.root.children[1].rules.lives" })
        assertNull(DotSpecEdits.parsePath("root.children"))
    }

    @Test fun htmlPageIsSandboxedAndReadsTaps() {
        val s = spec("37-medium-html-page.json")
        val node = (s.root as ColumnNode).children.single() as HtmlNode
        val doc = HtmlPage.document(node, s.theme)
        assertTrue(doc.contains("Content-Security-Policy"))
        assertTrue(doc.contains("connect-src 'none'"))
        assertTrue(doc.contains("--accent:#F472B6"))
        assertEquals(TapKind.SHEET, HtmlPage.readTap(s, """{"do":"sheet","title":"Nice"}""")?.kind)
        assertNull(HtmlPage.readTap(s, """{"do":"app","ios":"https"}"""))
        assertNull(HtmlPage.readTap(s, """{"do":"open","url":"x"}"""))
        assertNull(HtmlPage.readTap(s, "not json"))
    }

    @Test fun supportReportsWhatEachPlatformDoes() {
        val html = Support.of(spec("37-medium-html-page.json"))
        assertEquals(SupportLevel.SNAPSHOT, html.android.home)
        assertEquals(SupportLevel.LIVE, html.ios.app)
        val game = Support.of(spec("33-large-rules-shooter.json"))
        assertEquals(SupportLevel.TURNS, game.ios.home)
        assertTrue(game.android.full && game.ios.full)
        val plain = Support.of(spec("01-small-minimal-clock.json"))
        assertEquals(SupportLevel.LIVE, plain.android.home)
        val androidOnly = spec("36-medium-tap-actions.json").let { s ->
            val c = (s.root as RowNode).children[1] as ColumnNode
            s.copy(root = (s.root as RowNode).copy(children = listOf((s.root as RowNode).children[0], c.copy(tap = c.tap!!.copy(ios = null)))))
        }
        val sup = Support.of(androidOnly)
        assertTrue(sup.android.full)
        assertFalse(sup.ios.full)
    }

    @Test fun versionsAndAutoFix() {
        assertEquals(3, Versions.required(spec("36-medium-tap-actions.json")))
        val down = spec("37-medium-html-page.json").copy(v = 2)
        assertEquals(3, DotSpecAutoFix.fix(down).spec.v)
    }
}
