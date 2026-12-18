package io.github.ajeshab.dotspec

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GamesTest {
    private fun spec(root: Node, v: Int = 2) = DotSpec(v = v, size = WidgetSize.MEDIUM, root = root)

    @Test fun gameNodesAreV2AndOneAtMost() {
        val one = spec(ColumnNode(listOf(GameNode(GameKind.SNAKE))))
        assertTrue(DotSpecValidator.validate(one).isValid, DotSpecValidator.validate(one).toString())
        assertEquals("version", DotSpecValidator.validate(spec(GameNode(GameKind.SNAKE), v = 1)).errors.single().code)
        val two = spec(ColumnNode(listOf(GameNode(GameKind.SNAKE), GameNode(GameKind.SHOOTER))))
        assertTrue(DotSpecValidator.validate(two).errors.any { it.code == "games" })
        val big = spec(GameNode(GameKind.SHOOTER, cols = 40, rows = 2, speed = 11))
        assertEquals(3, DotSpecValidator.validate(big).errors.count { it.code == "range" })
        val fixed = DotSpecAutoFix.fix(big).spec
        assertTrue(DotSpecValidator.validate(fixed).isValid)
    }

    @Test fun gameNodesParseFromJson() {
        val json = """{"v":2,"size":"small","root":{"type":"game","kind":"shooter","cols":10,"rows":8}}"""
        val r = DotSpecJson.parse(json)
        assertTrue(r is DotSpecJson.ParseResult.Ok, r.toString())
        assertEquals(GameKind.SHOOTER, (r.spec.root as GameNode).kind)
        assertTrue(DotSpecValidator.validate(json).isValid)
    }

    @Test fun snakeMovesWrapsAndCannotReverse() {
        val s = Games.start(GameKind.SNAKE, 10, 6, seed = 7)
        assertEquals(GameCell(5, 3), s.snake.first())
        val right = Games.step(s, GameMove.WAIT)
        assertEquals(GameCell(6, 3), right.snake.first())
        assertEquals(3, right.snake.size)
        // Turning straight back is ignored.
        assertEquals(GameCell(7, 3), Games.step(right, GameMove.LEFT).snake.first())
        // Off the top edge comes back at the bottom.
        var up = Games.step(right, GameMove.UP)
        repeat(3) { up = Games.step(up, GameMove.WAIT) }
        assertEquals(GameCell(6, 5), up.snake.first())
    }

    @Test fun snakeEatsGrowsAndScores() {
        val s = Games.start(GameKind.SNAKE, 10, 6, seed = 7).copy(food = GameCell(6, 3))
        val ate = Games.step(s, GameMove.RIGHT)
        assertEquals(1, ate.score)
        assertEquals(4, ate.snake.size)
        assertTrue(ate.food != null && ate.food !in ate.snake)
    }

    @Test fun snakeEndsWhenItHitsItselfAndRestarts() {
        val s = Games.start(GameKind.SNAKE, 10, 6).copy(
            snake = listOf(GameCell(5, 3), GameCell(5, 4), GameCell(6, 4), GameCell(6, 3), GameCell(6, 2)),
            dir = GameMove.UP, next = GameMove.UP, score = 4, food = GameCell(0, 0),
        )
        val over = Games.step(s, GameMove.RIGHT)
        assertTrue(over.over)
        assertEquals(4, over.best)
        val again = Games.step(over, GameMove.UP)
        assertFalse(again.over)
        assertEquals(0, again.score)
        assertEquals(4, again.best)
        assertEquals(3, again.snake.size)
    }

    @Test fun shooterShootsAndLosesLives() {
        var s = Games.start(GameKind.SHOOTER, 8, 8, seed = 3)
        assertEquals(4, s.ship)
        assertEquals(3, s.lives)
        s = s.copy(enemies = listOf(GameCell(4, 2)))
        s = Games.step(s, GameMove.FIRE) // shot appears at row 6 and flies to row 5
        s = Games.step(s, GameMove.WAIT)
        s = Games.step(s, GameMove.WAIT)
        assertEquals(1, s.score, s.toString())
        assertTrue(GameCell(4, 2) !in s.enemies && GameCell(4, 3) !in s.enemies)
        // Nothing shot: enemies land and cost lives until the game ends.
        repeat(200) { s = Games.step(s, GameMove.WAIT).let { if (it.over) return@repeat else it } }
        assertTrue(Games.tick(s.copy(lives = 1, enemies = listOf(GameCell(0, 6)), tick = 1)).over)
    }

    @Test fun shooterShipStaysOnTheBoard() {
        var s = Games.start(GameKind.SHOOTER, 6, 6)
        repeat(10) { s = Games.steer(s, GameMove.LEFT) }
        assertEquals(0, s.ship)
        repeat(10) { s = Games.steer(s, GameMove.RIGHT) }
        assertEquals(5, s.ship)
    }

    @Test fun cellsAndEncodingRoundTrip() {
        val s = Games.start(GameKind.SNAKE, 8, 5, seed = 42)
        val cells = Games.cells(s)
        assertEquals(40, cells.size)
        assertEquals(GameCellKind.HEAD, cells[2 * 8 + 4])
        assertEquals(1, cells.count { it == GameCellKind.TARGET })
        assertEquals(s, Games.decode(Games.encode(s)))
        assertEquals(null, Games.decode("not json"))
    }

    @Test fun randomNumbersMatchTheSwiftLibrary() {
        // Same 64-bit LCG as DotSpecKit's Games.random; these values are pinned in both test suites.
        var seed = 1L
        val out = List(5) { Games.random(seed, 100).also { seed = it.second }.first }
        assertEquals(listOf(74, 53, 96, 70, 34), out)
        assertNotEquals(Games.start(GameKind.SNAKE, 12, 8, seed = 1).food, null)
    }
}
