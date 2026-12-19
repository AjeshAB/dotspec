package io.github.ajeshab.dotspec

/**
 * Plays v3 games described by [GameRules]. Pure functions over [GameState], with the same
 * order of steps, the same random numbers and the same results as `GameEngine` in DotSpecKit
 * (Swift); conformance/games.json replays the same moves on both and compares the states.
 *
 * One tick, in order: the player moves (steer) and falls (fall); every thing with a move moves,
 * meeting edges as its edge rule says; spawns place new things; hits are applied; spawns with
 * keep top up again; scoreEvery adds its point; value rules fire; then the game checks for a win. A button press (steer)
 * turns the player, or moves it straight away for step control, or fires; then hits, value
 * rules and the win check run again.
 */
internal object GameEngine {
    fun sig(r: GameRules): String =
        r.things.joinToString(",") { it.id } + "|" + r.spawn.size + "|" + r.hits.size + "|" + r.whenRules.size

    fun moves(r: GameRules): List<GameMove> {
        val dirs = when (r.player.axis) {
            GameAxis.BOTH -> listOf(GameMove.LEFT, GameMove.UP, GameMove.DOWN, GameMove.RIGHT)
            GameAxis.X -> listOf(GameMove.LEFT, GameMove.RIGHT)
            GameAxis.Y -> listOf(GameMove.UP, GameMove.DOWN)
        }
        if (r.player.fire == null) return dirs
        val mid = dirs.size / 2
        return dirs.take(mid) + GameMove.FIRE + dirs.drop(mid)
    }

    fun start(r: GameRules, cols: Int, rows: Int, seed: Long, best: Int): GameState {
        val w = W(GameState(kind = null, cols = cols, rows = rows, seed = seed, best = best, lives = r.lives, sig = sig(r)), r)
        w.placePlayer()
        r.spawn.forEachIndexed { i, sp -> w.spawnStart(i, sp) }
        return w.done()
    }

    fun restart(s: GameState, r: GameRules): GameState =
        start(r, s.cols, s.rows, Games.next(s.seed), maxOf(s.best, s.score))

    fun steer(s: GameState, r: GameRules, move: GameMove): GameState {
        if (s.over) return restart(s, r)
        val w = W(s, r)
        val p = r.player
        when (move) {
            GameMove.UP, GameMove.DOWN, GameMove.LEFT, GameMove.RIGHT -> {
                val allowed = when (p.axis) {
                    GameAxis.BOTH -> true
                    GameAxis.X -> move == GameMove.LEFT || move == GameMove.RIGHT
                    GameAxis.Y -> move == GameMove.UP || move == GameMove.DOWN
                }
                if (!allowed) return s
                when (p.control) {
                    GameControl.STEER -> {
                        val back = move == opposite(w.dir)
                        if (back && (w.snake.size > 1 || !p.reverse)) return s
                        w.next = move
                        return w.done()
                    }
                    GameControl.STEP -> {
                        val n = if (move == GameMove.UP) p.jump else 1
                        val (dx, dy) = delta(move)
                        repeat(n) { if (!w.over && !w.resetNow) w.movePlayer(dx, dy) }
                    }
                }
            }
            GameMove.FIRE -> {
                val f = p.fire ?: return s
                val t = w.index(f.thing)
                val m = r.things[t].move ?: return s
                if (w.ents.count { it.alive && it.t == t } >= f.max) return s
                val head = w.snake.first()
                val x = head.x + m.dx
                val y = head.y + m.dy
                if (x !in 0 until w.cols || y !in 0 until w.rows) return s
                if (w.ents.count { it.alive } >= Limits.GAME_MAX_ENTITIES) return s
                w.ents += w.newEnt(t, x, y)
            }
            GameMove.WAIT -> return s
        }
        w.resolve()
        if (!w.over) w.keepAll()
        w.values()
        w.checkEnd()
        return w.done()
    }

    fun tick(s: GameState, r: GameRules): GameState {
        if (s.over) return s
        val w = W(s, r)
        w.tick += 1
        val p = r.player
        if (p.control == GameControl.STEER && w.tick % p.every == 0) {
            w.dir = w.next
            val (dx, dy) = delta(w.dir)
            w.movePlayer(dx, dy)
        }
        if (!w.over && !w.resetNow && p.fall > 0 && w.tick % p.fall == 0) w.movePlayer(0, 1)
        w.resetNow = false
        if (!w.over) w.moveThings()
        if (!w.over) w.spawnTick()
        if (!w.over) w.resolve()
        if (!w.over) w.keepAll()
        if (!w.over && r.scoreEvery > 0 && w.tick % r.scoreEvery == 0) w.score += 1
        if (!w.over) w.values()
        if (!w.over) w.checkEnd()
        return w.done()
    }

    /** What to draw in each cell: 0 empty, n is thing n - 1. The player is drawn on top. */
    fun cells(s: GameState, r: GameRules): IntArray {
        val out = IntArray(s.cols * s.rows)
        fun put(x: Int, y: Int, t: Int) {
            if (x in 0 until s.cols && y in 0 until s.rows && t >= 0) out[y * s.cols + x] = t + 1
        }
        val idx = { id: String -> r.things.indexOfFirst { it.id == id } }
        s.ents.forEach { put(it.x, it.y, it.t) }
        val tail = r.player.tail?.let { idx(it.thing) } ?: -1
        s.snake.drop(1).forEach { put(it.x, it.y, tail) }
        val h = s.snake.firstOrNull() ?: return out
        r.player.body?.let { b -> val t = idx(b.thing); b.cells.forEach { put(h.x + it[0], h.y + it[1], t) } }
        put(h.x, h.y, idx(r.player.thing))
        return out
    }

    // ---- working state ----------------------------------------------------------------------

    private class E(var t: Int, var x: Int, var y: Int, var dx: Int, var dy: Int, var px: Int, var py: Int, var alive: Boolean = true)

    /** One part of the board that hits look at. */
    private class Actor(val t: Int, val x: Int, val y: Int, val ent: E?)

    private class W(val s: GameState, val r: GameRules) {
        val cols = s.cols
        val rows = s.rows
        var seed = s.seed
        var tick = s.tick
        var score = s.score
        var best = s.best
        var over = s.over
        var won = s.won
        var lives = s.lives
        var snake = s.snake
        var dir = s.dir
        var next = s.next
        var grow = s.grow
        var fired = s.fired
        var speed = s.speed
        var rates = if (s.rates.size == r.spawn.size) s.rates.toMutableList() else MutableList(r.spawn.size) { -1 }
        val ents = s.ents.map { E(it.t, it.x, it.y, it.dx, it.dy, it.px, it.py) }.toMutableList()
        /** Set by a reset action, so a move that was under way stops. */
        var resetNow = false

        val head = index(r.player.thing)
        val tailT = r.player.tail?.let { index(it.thing) } ?: -1
        val bodyT = r.player.body?.let { index(it.thing) } ?: -1

        fun index(id: String) = r.things.indexOfFirst { it.id == id }

        fun newEnt(t: Int, x: Int, y: Int): E {
            val m = r.things[t].move
            return E(t, x, y, m?.dx ?: 0, m?.dy ?: 0, x, y)
        }

        fun bodyCells(): List<Pair<Int, Int>> {
            val b = r.player.body ?: return emptyList()
            val h = snake.firstOrNull() ?: return emptyList()
            return b.cells.mapNotNull { c ->
                val x = h.x + c[0]
                val y = h.y + c[1]
                if (x in 0 until cols && y in 0 until rows) x to y else null
            }
        }

        fun occupied(): Set<Int> {
            val out = HashSet<Int>()
            ents.forEach { if (it.alive) out += it.y * cols + it.x }
            snake.forEach { out += it.y * cols + it.x }
            bodyCells().forEach { (x, y) -> out += y * cols + x }
            return out
        }

        // ---- the player

        fun startCells(): List<GameCell> {
            val p = r.player
            val hx = norm(p.x ?: (cols / 2), cols).coerceIn(0, cols - 1)
            val hy = norm(p.y ?: (rows / 2), rows).coerceIn(0, rows - 1)
            val d = toMove(p.dir)
            val (dx, dy) = delta(d)
            val n = p.tail?.length ?: 0
            return (0..n).map { i -> GameCell(mod(hx - i * dx, cols), mod(hy - i * dy, rows)) }
        }

        fun placePlayer() {
            snake = startCells()
            dir = toMove(r.player.dir)
            next = dir
            grow = 0
        }

        fun movePlayer(dx: Int, dy: Int) {
            val h = snake.first()
            var nx = h.x + dx
            var ny = h.y + dy
            val side = side(nx, ny)
            if (side != null) {
                edgeHits(head, side, null)
                if (over || resetNow) return
                when (r.player.edge) {
                    GameEdge.WRAP -> { nx = mod(nx, cols); ny = mod(ny, rows) }
                    GameEdge.LOSE -> { lose(); return }
                    else -> return
                }
            }
            val cell = GameCell(nx, ny)
            snake = if (r.player.tail == null) listOf(cell)
            else if (grow > 0) { grow -= 1; listOf(cell) + snake }
            else listOf(cell) + snake.dropLast(1)
        }

        // ---- things

        fun moveThings() {
            ents.forEach { it.px = it.x; it.py = it.y }
            for (e in ents.toList()) {
                if (!e.alive || over) continue
                val th = r.things[e.t]
                val m = th.move ?: continue
                if (tick % m.every != 0 || (e.dx == 0 && e.dy == 0)) continue
                var nx = e.x + e.dx
                var ny = e.y + e.dy
                val side = side(nx, ny)
                if (side != null) {
                    edgeHits(e.t, side, e)
                    if (!e.alive || over) continue
                    when (th.edge) {
                        GameEdge.WRAP -> { nx = mod(nx, cols); ny = mod(ny, rows) }
                        GameEdge.BOUNCE -> {
                            if (nx !in 0 until cols) e.dx = -e.dx
                            if (ny !in 0 until rows) e.dy = -e.dy
                            nx = e.x + e.dx
                            ny = e.y + e.dy
                            if (side(nx, ny) != null) { nx = e.x; ny = e.y }
                        }
                        GameEdge.STOP -> { nx = e.x; ny = e.y }
                        else -> { e.alive = false; continue }
                    }
                }
                e.x = nx
                e.y = ny
            }
        }

        // ---- spawns

        fun candidates(sp: GameSpawn): List<Int> = when (sp.at) {
            SpawnAt.RANDOM -> (0 until cols * rows).toList()
            SpawnAt.TOP -> (0 until cols).map { it }
            SpawnAt.BOTTOM -> (0 until cols).map { (rows - 1) * cols + it }
            SpawnAt.LEFT -> (0 until rows).map { it * cols }
            SpawnAt.RIGHT -> (0 until rows).map { it * cols + cols - 1 }
            SpawnAt.CELLS -> sp.cells.orEmpty().filter { it.size == 2 }.map { norm(it[1], rows) * cols + norm(it[0], cols) }
                .filter { it in 0 until cols * rows }
            SpawnAt.AREA -> sp.area?.let { a ->
                val x0 = norm(a.x, cols)
                val y0 = norm(a.y, rows)
                (y0 until minOf(rows, y0 + a.h)).flatMap { y -> (x0 until minOf(cols, x0 + a.w)).map { x -> y * cols + x } }
            }.orEmpty()
        }

        fun count(t: Int) = ents.count { it.alive && it.t == t }

        fun roomFor(sp: GameSpawn, t: Int) = count(t) < sp.max && ents.count { it.alive } < Limits.GAME_MAX_ENTITIES

        /** One thing at a random free candidate cell. Uses one random number even when none is free. */
        fun spawnOne(sp: GameSpawn, t: Int): Boolean {
            val c = candidates(sp)
            if (c.isEmpty()) return false
            val (start, nextSeed) = Games.random(seed, c.size)
            seed = nextSeed
            val taken = occupied()
            for (i in c.indices) {
                val n = c[(start + i) % c.size]
                if (n !in taken) {
                    ents += newEnt(t, n % cols, n / cols)
                    return true
                }
            }
            return false
        }

        fun keepUp(sp: GameSpawn, t: Int) {
            var guard = 0
            while (count(t) < sp.keep && roomFor(sp, t) && guard++ < Limits.GAME_KEEP_MAX) {
                if (!spawnOne(sp, t)) break
            }
        }

        fun spawnStart(i: Int, sp: GameSpawn) {
            val t = index(sp.thing)
            if (t < 0) return
            if (sp.at == SpawnAt.CELLS || sp.at == SpawnAt.AREA) {
                val c = candidates(sp)
                var left = sp.start ?: c.size
                val taken = occupied().toMutableSet()
                for (n in c) {
                    if (left <= 0 || !roomFor(sp, t)) break
                    if (n in taken) continue
                    ents += newEnt(t, n % cols, n / cols)
                    taken += n
                    left -= 1
                }
            } else {
                repeat(sp.start ?: 0) { if (roomFor(sp, t)) spawnOne(sp, t) }
            }
            keepUp(sp, t)
        }

        /** Tops up every spawn with keep, after hits have removed things. */
        fun keepAll() {
            r.spawn.forEach { sp -> val t = index(sp.thing); if (t >= 0) keepUp(sp, t) }
        }

        fun spawnTick() {
            r.spawn.forEachIndexed { i, sp ->
                val t = index(sp.thing)
                if (t < 0) return@forEachIndexed
                val every = rates.getOrNull(i)?.takeIf { it >= 0 } ?: sp.every
                if (every > 0 && tick % every == 0 && roomFor(sp, t)) spawnOne(sp, t)
                keepUp(sp, t)
            }
        }

        // ---- hits

        fun actors(): List<Actor> {
            val out = ArrayList<Actor>()
            ents.forEach { if (it.alive) out += Actor(it.t, it.x, it.y, it) }
            snake.firstOrNull()?.let { out += Actor(head, it.x, it.y, null) }
            if (bodyT >= 0) bodyCells().forEach { (x, y) -> out += Actor(bodyT, x, y, null) }
            if (tailT >= 0) snake.drop(1).forEach { out += Actor(tailT, it.x, it.y, null) }
            return out
        }

        fun meet(a: Actor, b: Actor): Boolean {
            if (a.x == b.x && a.y == b.y) return true
            val ea = a.ent ?: return false
            val eb = b.ent ?: return false
            return ea.px == eb.x && ea.py == eb.y && eb.px == ea.x && eb.py == ea.y && (ea.px != ea.x || ea.py != ea.y)
        }

        fun resolve() {
            for (h in r.hits) {
                if (over) return
                if (h.b in Limits.GAME_EDGES) continue
                val ai = index(h.a)
                val bi = index(h.b)
                if (ai < 0 || bi < 0) continue
                val all = actors()
                val aa = all.filter { it.t == ai }
                val bb = all.filter { it.t == bi }
                resetNow = false
                outer@ for ((i, a) in aa.withIndex()) {
                    for ((j, b) in bb.withIndex()) {
                        if (ai == bi && j <= i) continue
                        if (a === b) continue
                        if (a.ent?.alive == false) break
                        if (b.ent?.alive == false) continue
                        if (!meet(a, b)) continue
                        apply(h.actions, h.points, a.ent, b.ent)
                        if (over || resetNow) break@outer
                    }
                }
                resetNow = false
            }
        }

        fun edgeHits(t: Int, side: String, e: E?) {
            for (h in r.hits) {
                if (h.b != side || index(h.a) != t) continue
                apply(h.actions, h.points, e, null)
                if (over || resetNow || e?.alive == false) return
            }
        }

        fun apply(actions: List<HitAction>, points: Int, a: E?, b: E?) {
            for (act in actions) when (act) {
                HitAction.REMOVE_A -> a?.alive = false
                HitAction.REMOVE_B -> b?.alive = false
                HitAction.SCORE -> score += points
                HitAction.GROW -> if (r.player.tail != null) grow += 1
                HitAction.LIFE -> { lives -= 1; if (lives <= 0) lose() }
                HitAction.LOSE -> lose()
                HitAction.WIN -> { over = true; won = true }
                HitAction.BOUNCE_A -> a?.let { bounce(it) }
                HitAction.BOUNCE_B -> b?.let { bounce(it) }
                HitAction.RESET -> { placePlayer(); resetNow = true }
            }
        }

        fun bounce(e: E) {
            if (e.dy != 0) e.dy = -e.dy else e.dx = -e.dx
            e.x = e.px
            e.y = e.py
        }

        fun lose() { over = true; won = false; lives = lives.coerceAtLeast(0) }

        // ---- value rules and the end

        fun values() {
            r.whenRules.forEachIndexed { i, w ->
                if (over || fired and (1 shl i) != 0) return@forEachIndexed
                val v = when (w.value) {
                    GameValue.SCORE -> score
                    GameValue.TICK -> tick
                    GameValue.LIVES -> lives
                    GameValue.LENGTH -> snake.size - 1
                }
                val reached = if (w.value == GameValue.LIVES) v <= w.at else v >= w.at
                if (!reached) return@forEachIndexed
                fired = fired or (1 shl i)
                w.speed?.let { speed = it }
                if (w.spawn != null && w.every != null && w.spawn in rates.indices) rates[w.spawn] = w.every
                apply(w.actions, w.points, null, null)
                resetNow = false
            }
        }

        fun checkEnd() {
            if (over) return
            when {
                r.goal > 0 && score >= r.goal -> { over = true; won = true }
                r.clear != null && index(r.clear) >= 0 && count(index(r.clear)) == 0 -> { over = true; won = true }
                snake.size + bodyCells().size >= cols * rows -> { over = true; won = true }
            }
        }

        fun side(x: Int, y: Int): String? = when {
            y < 0 -> "top"
            y >= rows -> "bottom"
            x < 0 -> "left"
            x >= cols -> "right"
            else -> null
        }

        fun done(): GameState {
            val live = ents.filter { it.alive }.map { GameEnt(it.t, it.x, it.y, it.dx, it.dy, it.px, it.py) }
            return s.copy(
                seed = seed, tick = tick, score = score, over = over, won = won, lives = lives,
                best = if (over) maxOf(best, score) else best,
                snake = snake, dir = dir, next = next, grow = grow, fired = fired, speed = speed,
                rates = if (rates.all { it < 0 }) emptyList() else rates.toList(),
                ents = live,
            )
        }
    }

    private fun toMove(d: GameDir): GameMove = when (d) {
        GameDir.UP -> GameMove.UP
        GameDir.DOWN -> GameMove.DOWN
        GameDir.LEFT -> GameMove.LEFT
        GameDir.RIGHT -> GameMove.RIGHT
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

    private fun mod(a: Int, n: Int) = ((a % n) + n) % n

    private fun norm(v: Int, n: Int) = if (v < 0) n + v else v
}
