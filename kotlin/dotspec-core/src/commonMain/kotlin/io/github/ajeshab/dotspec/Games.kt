package io.github.ajeshab.dotspec

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A button or swipe on a game node. WAIT lets time pass without input. */
enum class GameMove { UP, DOWN, LEFT, RIGHT, FIRE, WAIT }

/** A cell on the board, 0-based from the top left. */
@Serializable
data class GameCell(val x: Int, val y: Int)

/**
 * Everything about one game in progress. Hosts keep it between taps (a home-screen widget
 * stores it per placed widget) and hand it back to the renderer. Swift's DotSpecKit uses the
 * same rules and the same random numbers, and encodes the same JSON.
 */
@Serializable
data class GameState(
    val kind: GameKind,
    val cols: Int,
    val rows: Int,
    /** Random-number state; the same seed always plays out the same way. */
    val seed: Long,
    val tick: Int = 0,
    val score: Int = 0,
    val best: Int = 0,
    val over: Boolean = false,
    val lives: Int = 0,
    /** Snake: head first. */
    val snake: List<GameCell> = emptyList(),
    /** Snake: the way it last moved, and the way it moves next. */
    val dir: GameMove = GameMove.RIGHT,
    val next: GameMove = GameMove.RIGHT,
    val food: GameCell? = null,
    /** Shooter: the ship's column on the bottom row. */
    val ship: Int = 0,
    val enemies: List<GameCell> = emptyList(),
    val shots: List<GameCell> = emptyList(),
)

/** What is drawn in one cell. */
object GameCellKind {
    const val EMPTY = 0
    /** Snake body, or the ship's wings. */
    const val BODY = 1
    /** Snake head, or the ship. */
    const val HEAD = 2
    /** Food, or an enemy. */
    const val TARGET = 3
    /** A shot. */
    const val SHOT = 4
}

/**
 * The rules of the games a [GameNode] plays. Pure functions: hosts call [steer] when a button
 * is pressed and [tick] to let time pass, or [step] (both at once) for one move on a home
 * screen, where every tap is a turn.
 *
 * Snake wraps around the edges, grows when it eats and ends when it runs into itself.
 * In the shooter the ship moves along the bottom row and fires upwards; enemies fall one row
 * every two ticks, a new one appears every three, and each one that reaches the bottom costs
 * a life (three to start).
 */
object Games {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** The game node in this spec, if any (a spec has at most one). */
    fun find(spec: DotSpec): GameNode? {
        var found: GameNode? = null
        spec.root.walk { n, _ -> if (found == null && n is GameNode) found = n }
        return found
    }

    /** A new game for [node]. */
    fun start(node: GameNode, seed: Long = 1L, best: Int = 0): GameState =
        start(node.kind, node.cols, node.rows, seed, best)

    fun start(kind: GameKind, cols: Int, rows: Int, seed: Long = 1L, best: Int = 0): GameState {
        val base = GameState(kind = kind, cols = cols, rows = rows, seed = seed, best = best)
        return when (kind) {
            GameKind.SNAKE -> {
                val y = rows / 2
                val x = cols / 2
                val body = (0 until 3).map { GameCell((x - it).mod(cols), y) }
                val (food, s) = freeCell(base.seed, cols, rows, body.toSet())
                base.copy(snake = body, food = food, seed = s)
            }
            GameKind.SHOOTER -> base.copy(ship = cols / 2, lives = 3)
        }
    }

    /** True when [state] belongs to [node] (same game and board), so a host can keep using it. */
    fun matches(state: GameState, node: GameNode): Boolean =
        state.kind == node.kind && state.cols == node.cols && state.rows == node.rows

    /** The buttons a game shows, in order. */
    fun moves(kind: GameKind): List<GameMove> = when (kind) {
        GameKind.SNAKE -> listOf(GameMove.LEFT, GameMove.UP, GameMove.DOWN, GameMove.RIGHT)
        GameKind.SHOOTER -> listOf(GameMove.LEFT, GameMove.FIRE, GameMove.RIGHT)
    }

    /** The board's size in dp: cols x rows cells with gaps between them. */
    fun boardSize(node: GameNode): Pair<Int, Int> =
        (node.cols * node.cell + (node.cols - 1) * node.gap) to (node.rows * node.cell + (node.rows - 1) * node.gap)

    /** The label drawn on a move's button. Plain arrows: they have no emoji form on any platform. */
    fun glyph(move: GameMove): String = when (move) {
        GameMove.UP -> "\u2191"
        GameMove.DOWN -> "\u2193"
        GameMove.LEFT -> "\u2190"
        GameMove.RIGHT -> "\u2192"
        GameMove.FIRE -> "\u25CF"
        GameMove.WAIT -> "\u00B7"
    }

    /** Milliseconds between ticks in apps, from the node's speed (1 slow, 10 fast). */
    fun tickMillis(speed: Int): Long = (560 - speed.coerceIn(1, 10) * 45).toLong()

    /** One turn: the move, then one tick. A finished game starts again on any move. */
    fun step(state: GameState, move: GameMove): GameState =
        if (state.over) restart(state) else tick(steer(state, move))

    /** Applies a button press without letting time pass. A finished game starts again. */
    fun steer(state: GameState, move: GameMove): GameState {
        if (state.over) return restart(state)
        return when (state.kind) {
            GameKind.SNAKE -> when (move) {
                GameMove.UP, GameMove.DOWN, GameMove.LEFT, GameMove.RIGHT ->
                    if (state.snake.size > 1 && move == opposite(state.dir)) state else state.copy(next = move)
                else -> state
            }
            GameKind.SHOOTER -> when (move) {
                GameMove.LEFT -> state.copy(ship = (state.ship - 1).coerceAtLeast(0))
                GameMove.RIGHT -> state.copy(ship = (state.ship + 1).coerceAtMost(state.cols - 1))
                GameMove.FIRE -> {
                    val shot = GameCell(state.ship, state.rows - 2)
                    if (shot in state.shots) state else state.copy(shots = state.shots + shot)
                }
                else -> state
            }
        }
    }

    /** Lets one unit of time pass. */
    fun tick(state: GameState): GameState {
        if (state.over) return state
        return when (state.kind) {
            GameKind.SNAKE -> tickSnake(state)
            GameKind.SHOOTER -> tickShooter(state)
        }
    }

    /** What to draw in each cell, row by row ([GameCellKind]). */
    fun cells(state: GameState): IntArray {
        val out = IntArray(state.cols * state.rows)
        fun put(c: GameCell, kind: Int) {
            if (c.x in 0 until state.cols && c.y in 0 until state.rows) out[c.y * state.cols + c.x] = kind
        }
        when (state.kind) {
            GameKind.SNAKE -> {
                state.food?.let { put(it, GameCellKind.TARGET) }
                state.snake.drop(1).forEach { put(it, GameCellKind.BODY) }
                state.snake.firstOrNull()?.let { put(it, GameCellKind.HEAD) }
            }
            GameKind.SHOOTER -> {
                state.enemies.forEach { put(it, GameCellKind.TARGET) }
                state.shots.forEach { put(it, GameCellKind.SHOT) }
                val y = state.rows - 1
                put(GameCell(state.ship - 1, y), GameCellKind.BODY)
                put(GameCell(state.ship + 1, y), GameCellKind.BODY)
                put(GameCell(state.ship, y), GameCellKind.HEAD)
            }
        }
        return out
    }

    /** The short line under the board: the score, or that the game is over. */
    fun status(state: GameState): String = when {
        state.over -> "OVER ${state.score}"
        state.kind == GameKind.SHOOTER -> "${state.score} ${"+".repeat(state.lives.coerceIn(0, 3))}"
        else -> "${state.score}"
    }

    fun encode(state: GameState): String = json.encodeToString(GameState.serializer(), state)

    fun decode(text: String?): GameState? =
        text?.let { runCatching { json.decodeFromString(GameState.serializer(), it) }.getOrNull() }

    // ---- rules ------------------------------------------------------------------------------

    private fun restart(state: GameState): GameState =
        start(state.kind, state.cols, state.rows, next(state.seed), maxOf(state.best, state.score))

    private fun tickSnake(s: GameState): GameState {
        val dir = s.next
        val head = s.snake.first()
        val (dx, dy) = delta(dir)
        val newHead = GameCell((head.x + dx).mod(s.cols), (head.y + dy).mod(s.rows))
        val eats = newHead == s.food
        val body = if (eats) s.snake else s.snake.dropLast(1)
        if (newHead in body) return s.copy(dir = dir, over = true, best = maxOf(s.best, s.score), tick = s.tick + 1)
        val snake = listOf(newHead) + body
        if (!eats) return s.copy(snake = snake, dir = dir, tick = s.tick + 1)
        val score = s.score + 1
        if (snake.size >= s.cols * s.rows) {
            return s.copy(snake = snake, dir = dir, food = null, score = score, over = true, best = maxOf(s.best, score), tick = s.tick + 1)
        }
        val (food, seed) = freeCell(s.seed, s.cols, s.rows, snake.toSet())
        return s.copy(snake = snake, dir = dir, food = food, seed = seed, score = score, tick = s.tick + 1)
    }

    private fun tickShooter(s: GameState): GameState {
        val tick = s.tick + 1
        var score = s.score
        var enemies = s.enemies
        // Shots fly up one row; anything they reach is destroyed.
        var shots = s.shots.map { GameCell(it.x, it.y - 1) }.filter { it.y >= 0 }
        fun hits() {
            val hit = shots.filter { it in enemies }.toSet()
            if (hit.isNotEmpty()) {
                score += hit.size
                enemies = enemies.filterNot { it in hit }
                shots = shots.filterNot { it in hit }
            }
        }
        hits()
        // Enemies fall one row every second tick.
        var lives = s.lives
        if (tick % 2 == 0) {
            val moved = enemies.map { GameCell(it.x, it.y + 1) }
            // A shot just below an enemy meets it on the way down.
            val met = moved.filter { e -> shots.any { it.x == e.x && it.y == e.y } }.toSet()
            score += met.size
            shots = shots.filterNot { sh -> met.any { it.x == sh.x && it.y == sh.y } }
            val landed = moved.filter { it !in met && it.y >= s.rows - 1 }
            lives -= landed.size
            enemies = moved.filter { it !in met && it.y < s.rows - 1 }
        }
        // A new enemy every third tick, in a free column of the top row.
        var seed = s.seed
        if (tick % 3 == 1) {
            val (x, next) = random(seed, s.cols)
            seed = next
            val e = GameCell(x, 0)
            if (e !in enemies) enemies = enemies + e
        }
        hits()
        val over = lives <= 0
        return s.copy(
            tick = tick, score = score, lives = lives.coerceAtLeast(0), enemies = enemies, shots = shots,
            seed = seed, over = over, best = if (over) maxOf(s.best, score) else s.best,
        )
    }

    private fun delta(m: GameMove): Pair<Int, Int> = when (m) {
        GameMove.UP -> 0 to -1
        GameMove.DOWN -> 0 to 1
        GameMove.LEFT -> -1 to 0
        GameMove.RIGHT -> 1 to 0
        else -> 0 to 0
    }

    private fun opposite(m: GameMove): GameMove = when (m) {
        GameMove.UP -> GameMove.DOWN
        GameMove.DOWN -> GameMove.UP
        GameMove.LEFT -> GameMove.RIGHT
        GameMove.RIGHT -> GameMove.LEFT
        else -> m
    }

    /** A random free cell, scanning forward from a random start so it always ends. */
    private fun freeCell(seed: Long, cols: Int, rows: Int, taken: Set<GameCell>): Pair<GameCell?, Long> {
        val total = cols * rows
        val (start, next) = random(seed, total)
        for (i in 0 until total) {
            val n = (start + i) % total
            val c = GameCell(n % cols, n / cols)
            if (c !in taken) return c to next
        }
        return null to next
    }

    /** The next random-number state (a 64-bit linear congruential generator). */
    fun next(seed: Long): Long = seed * 6364136223846793005L + 1442695040888963407L

    /** A number from 0 until [bound] and the new state. */
    fun random(seed: Long, bound: Int): Pair<Int, Long> {
        val n = next(seed)
        return ((n ushr 33) % bound).toInt() to n
    }
}
