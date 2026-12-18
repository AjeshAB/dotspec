package io.github.ajeshab.dotspec

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GameRulesTest {
    private val samples = File(System.getProperty("dotspec.samples"))
    private val corpus = File(System.getProperty("dotspec.conformance"), "games.json")

    private fun game(name: String): GameNode {
        val spec = (DotSpecJson.parse(File(samples, name).readText()) as DotSpecJson.ParseResult.Ok).spec
        return assertNotNull(Games.find(spec))
    }

    private fun play(node: GameNode, seed: Long, moves: String): GameState {
        var s = Games.start(node, seed)
        for (c in moves) {
            val m = when (c) { 'L' -> GameMove.LEFT; 'R' -> GameMove.RIGHT; 'U' -> GameMove.UP; 'D' -> GameMove.DOWN; 'F' -> GameMove.FIRE; else -> GameMove.WAIT }
            s = Games.step(s, node, m)
        }
        return s
    }

    @Test fun snakeEatsGrowsAndDiesOnItself() {
        val node = game("32-large-rules-snake.json")
        val s = Games.start(node, 3)
        assertEquals(GameCell(8, 6), s.snake.first())
        assertEquals(3, s.snake.size)
        assertEquals(1, s.ents.size)
        // Drive straight at the food: right along the row, then to its row.
        val food = s.ents.single()
        var st = s
        var guard = 0
        while (st.score == 0 && guard++ < 60) {
            val h = st.snake.first()
            val move = when {
                h.x != food.x -> if (st.dir == GameMove.LEFT) GameMove.LEFT else GameMove.RIGHT
                h.y < food.y -> GameMove.DOWN
                else -> GameMove.UP
            }
            st = Games.step(st, node, move)
        }
        assertEquals(1, st.score)
        assertEquals(1, st.ents.size, "a new food appears")
        st = Games.step(st, node, GameMove.WAIT)
        assertEquals(4, st.snake.size)
        // A tight loop of four turns bites the tail once the snake is long enough.
        var t = st
        repeat(3) { t = t.copy(grow = t.grow + 1) }
        t = Games.step(t, node, GameMove.WAIT)
        t = Games.step(t, node, GameMove.WAIT)
        t = Games.step(t, node, GameMove.WAIT)
        val turns = listOf(GameMove.DOWN, GameMove.LEFT, GameMove.UP)
        val order = if (t.dir == GameMove.RIGHT || t.dir == GameMove.LEFT) turns else listOf(GameMove.LEFT, GameMove.UP, GameMove.RIGHT)
        order.forEach { t = Games.step(t, node, it) }
        assertTrue(t.over && !t.won, Games.status(t, node))
        assertEquals("OVER ${t.score}", Games.status(t, node))
        // Any move then starts again, with the best score kept.
        val again = Games.step(t, node, GameMove.UP)
        assertFalse(again.over)
        assertEquals(t.score, again.best)
    }

    @Test fun shooterFiresAndLosesLives() {
        val node = game("33-large-rules-shooter.json")
        assertEquals(listOf(GameMove.LEFT, GameMove.FIRE, GameMove.RIGHT), Games.moves(node))
        val s = Games.start(node, 5)
        assertEquals(GameCell(6, 11), s.snake.single())
        val fired = Games.steer(s, node, GameMove.FIRE)
        assertEquals(GameCell(6, 10), fired.ents.single().let { GameCell(it.x, it.y) })
        val moved = Games.steer(s, node, GameMove.LEFT)
        assertEquals(5, moved.snake.single().x)
        // Waiting lets aliens reach the bottom and take all three lives.
        var w = s
        repeat(200) { if (!w.over) w = Games.step(w, node, GameMove.WAIT) }
        assertTrue(w.over && !w.won)
        assertEquals(0, w.lives)
        // Board paint: wings either side of the ship.
        val p = Games.paint(s, node)
        assertEquals(1, p[11 * 13 + 6])
        assertEquals(2, p[11 * 13 + 5])
        assertEquals(2, p[11 * 13 + 7])
        assertEquals("0 +++", Games.status(s, node))
    }

    @Test fun breakoutStartsWithBricksAndBall() {
        val node = game("34-large-rules-breakout.json")
        val s = Games.start(node, 1)
        assertEquals(30, s.ents.count { it.t == 3 })
        assertEquals(1, s.ents.count { it.t == 2 })
        var w = s
        repeat(300) { if (!w.over) w = Games.step(w, node, GameMove.WAIT) }
        assertTrue(w.score > 0 || w.over)
    }

    @Test fun valueRulesFireOnce() {
        val node = game("35-medium-rules-dodge.json")
        var s = Games.start(node, 9)
        repeat(130) { if (!s.over) s = Games.tick(s, node).let { if (it.over) it else it } }
        if (!s.over) {
            assertEquals(7, s.speed)
            assertEquals(listOf(2), s.rates)
            assertEquals(1, s.fired)
        }
    }

    @Test fun stateSurvivesJsonAndMatchesItsNode() {
        val node = game("33-large-rules-shooter.json")
        val s = play(node, 11, "FLLFRRRF..F")
        val back = Games.decode(Games.encode(s))
        assertEquals(s, back)
        assertTrue(Games.matches(s, node))
        assertFalse(Games.matches(s, game("32-large-rules-snake.json")))
    }

    // ---- shared replay corpus: Swift's DotSpecKit plays the same moves and must match.

    private val cases = listOf(
        Triple("32-large-rules-snake.json", 3L, "RRRDDDLLLUUURRRRRRDDDDDDLL....UU"),
        Triple("33-large-rules-shooter.json", 5L, "FLFLFRRFRFRF.F.F.FLLLFFF........FFRRRF"),
        Triple("34-large-rules-breakout.json", 1L, "LLLL....RRRR....LL..RR..LLLRRR" + ".".repeat(40)),
        Triple("35-medium-rules-dodge.json", 9L, "LLRRLLRR" + ".".repeat(30) + "RRLL"),
    )

    private fun snapshot(name: String, seed: Long, moves: String): JsonObject {
        val node = game(name)
        val s = play(node, seed, moves)
        val p = Games.paint(s, node)
        val rows = (0 until s.rows).map { y -> (0 until s.cols).joinToString("") { x -> p[y * s.cols + x].toString() } }
        return JsonObject(mapOf(
            "sample" to JsonPrimitive(name), "seed" to JsonPrimitive(seed), "moves" to JsonPrimitive(moves),
            "score" to JsonPrimitive(s.score), "lives" to JsonPrimitive(s.lives), "tick" to JsonPrimitive(s.tick),
            "over" to JsonPrimitive(s.over), "won" to JsonPrimitive(s.won), "rng" to JsonPrimitive(s.seed.toString()),
            "status" to JsonPrimitive(Games.status(s, node)),
            "board" to JsonArray(rows.map { JsonPrimitive(it) }),
        ))
    }

    @Test fun replayCorpusMatches() {
        val now = JsonArray(cases.map { (n, s, m) -> snapshot(n, s, m) })
        val pretty = Json { prettyPrint = true }
        if (System.getProperty("dotspec.regen") == "true" || !corpus.exists()) {
            corpus.writeText(pretty.encodeToString(JsonArray.serializer(), now) + "\n")
        }
        val saved = Json.parseToJsonElement(corpus.readText()).jsonArray
        assertEquals(saved.size, now.size)
        saved.zip(now).forEach { (a, b) -> assertEquals(a, b, "replay of ${a.jsonObject["sample"]}") }
    }
}
