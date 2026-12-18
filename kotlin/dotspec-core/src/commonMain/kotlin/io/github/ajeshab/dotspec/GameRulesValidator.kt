package io.github.ajeshab.dotspec

/**
 * Checks v3 game rules. Codes: `thing` for a missing or repeated thing id, `rules` for rules
 * that can't work together, `range` and `color` as everywhere else. Swift's DotSpecKit and the
 * Rust crate make the same checks in the same order (see conformance/invalid.json).
 */
internal object GameRulesValidator {
    private val idPattern = Regex(Limits.DATA_KEY)

    fun check(r: GameRules, cols: Int, rows: Int, path: String, issues: MutableList<Issue>) {
        fun err(p: String, code: String, msg: String) { issues += Issue(p, code, msg) }
        fun range(p: String, v: Int, min: Int, max: Int) {
            if (v < min || v > max) err(p, "range", "Must be between $min and $max (got $v).")
        }
        fun coord(p: String, x: Int, y: Int) {
            if (x < -cols || x >= cols || y < -rows || y >= rows) {
                err(p, "range", "The cell [$x, $y] is off the ${cols}x$rows board (negative numbers count from the right or bottom).")
            }
        }

        // Things
        if (r.things.isEmpty() || r.things.size > Limits.GAME_MAX_THINGS) {
            err("$path.things", "rules", "A game needs 1 to ${Limits.GAME_MAX_THINGS} things.")
        }
        val ids = mutableSetOf<String>()
        r.things.forEachIndexed { i, t ->
            val p = "$path.things[$i]"
            when {
                !idPattern.matches(t.id) -> err("$p.id", "thing", "Thing ids are lowercase letters, digits and _, starting with a letter, up to 16 chars.")
                t.id in Limits.GAME_EDGES -> err("$p.id", "thing", "\"${t.id}\" names an edge of the board; pick another id.")
                !ids.add(t.id) -> err("$p.id", "thing", "Two things are called \"${t.id}\".")
            }
            if (!Colors.isRef(t.color)) err("$p.color", "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.")
            if (!t.opacity.isFinite() || t.opacity < Limits.GAME_OPACITY_MIN || t.opacity > 1.0) {
                err("$p.opacity", "range", "opacity goes from ${Limits.GAME_OPACITY_MIN} to 1.")
            }
            t.move?.let { m ->
                range("$p.move.dx", m.dx, -1, 1)
                range("$p.move.dy", m.dy, -1, 1)
                range("$p.move.every", m.every, 1, Limits.GAME_EVERY_MAX)
                if (m.dx == 0 && m.dy == 0) err("$p.move", "rules", "A move needs dx or dy.")
            }
            if (t.edge == GameEdge.LOSE) err("$p.edge", "rules", "Things can remove, wrap, bounce or stop at the edge; lose is for the player.")
        }
        fun known(p: String, id: String) {
            if (id !in ids) err(p, "thing", "No thing is called \"$id\". Things: ${ids.joinToString()}.")
        }

        // Player
        val pl = r.player
        val pp = "$path.player"
        known("$pp.thing", pl.thing)
        if (pl.x != null || pl.y != null) coord(pp, pl.x ?: 0, pl.y ?: 0)
        range("$pp.every", pl.every, 1, Limits.GAME_EVERY_MAX)
        range("$pp.fall", pl.fall, 0, Limits.GAME_EVERY_MAX)
        range("$pp.jump", pl.jump, 1, Limits.GAME_JUMP_MAX)
        if (pl.edge == GameEdge.REMOVE || pl.edge == GameEdge.BOUNCE) err("$pp.edge", "rules", "The player can wrap, stop or lose at the edge.")
        val parts = mutableSetOf(pl.thing)
        pl.tail?.let { t ->
            known("$pp.tail.thing", t.thing)
            range("$pp.tail.length", t.length, 0, Limits.GAME_TAIL_MAX)
            if (t.thing == pl.thing) err("$pp.tail.thing", "rules", "The tail needs its own thing, so hits can tell the head from the tail.")
            parts += t.thing
        }
        pl.body?.let { b ->
            known("$pp.body.thing", b.thing)
            if (b.cells.isEmpty() || b.cells.size > Limits.GAME_BODY_MAX) err("$pp.body.cells", "rules", "A body has 1 to ${Limits.GAME_BODY_MAX} cells.")
            b.cells.forEachIndexed { i, c ->
                val reach = Limits.GAME_BODY_REACH
                if (c.size != 2) err("$pp.body.cells[$i]", "rules", "Each cell is [dx, dy].")
                else if (c.any { it < -reach || it > reach } || (c[0] == 0 && c[1] == 0)) {
                    err("$pp.body.cells[$i]", "range", "Body cells are offsets from -$reach to $reach, not [0, 0].")
                }
            }
            parts += b.thing
        }
        pl.fire?.let { f ->
            known("$pp.fire.thing", f.thing)
            range("$pp.fire.max", f.max, 1, Limits.GAME_FIRE_MAX)
            if (f.thing in parts) err("$pp.fire.thing", "rules", "The player can't fire a part of itself.")
            else if (r.things.firstOrNull { it.id == f.thing }?.move == null) err("$pp.fire.thing", "rules", "A fired thing needs a move.")
        }

        // Spawns
        if (r.spawn.size > Limits.GAME_MAX_SPAWNS) err("$path.spawn", "rules", "At most ${Limits.GAME_MAX_SPAWNS} spawns.")
        r.spawn.forEachIndexed { i, s ->
            val p = "$path.spawn[$i]"
            known("$p.thing", s.thing)
            if (s.thing in parts) err("$p.thing", "rules", "The player, its tail and its body are placed by the player, not spawned.")
            s.start?.let { range("$p.start", it, 0, Limits.GAME_SPAWN_START_MAX) }
            range("$p.every", s.every, 0, Limits.GAME_SPAWN_EVERY_MAX)
            range("$p.keep", s.keep, 0, Limits.GAME_KEEP_MAX)
            range("$p.max", s.max, 1, Limits.GAME_MAX_ENTITIES)
            when (s.at) {
                SpawnAt.CELLS -> {
                    val cells = s.cells
                    if (cells.isNullOrEmpty()) err("$p.cells", "rules", "at cells needs a list of [x, y] cells.")
                    else if (cells.size > Limits.GAME_SPAWN_CELLS_MAX) err("$p.cells", "rules", "At most ${Limits.GAME_SPAWN_CELLS_MAX} cells.")
                    else cells.forEachIndexed { j, c ->
                        if (c.size != 2) err("$p.cells[$j]", "rules", "Each cell is [x, y].") else coord("$p.cells[$j]", c[0], c[1])
                    }
                    if (s.area != null) err("$p.area", "rules", "area is only for at area.")
                }
                SpawnAt.AREA -> {
                    val a = s.area
                    if (a == null) err("$p.area", "rules", "at area needs an area.")
                    else {
                        coord("$p.area", a.x, a.y)
                        val x0 = if (a.x < 0) cols + a.x else a.x
                        val y0 = if (a.y < 0) rows + a.y else a.y
                        if (a.w < 1 || a.h < 1 || x0 + a.w > cols || y0 + a.h > rows) err("$p.area", "range", "The area must fit on the ${cols}x$rows board.")
                    }
                    if (s.cells != null) err("$p.cells", "rules", "cells is only for at cells.")
                }
                else -> if (s.cells != null || s.area != null) err(p, "rules", "cells and area are only for at cells and at area.")
            }
        }

        // Hits
        if (r.hits.size > Limits.GAME_MAX_HITS) err("$path.hits", "rules", "At most ${Limits.GAME_MAX_HITS} hits.")
        r.hits.forEachIndexed { i, h ->
            val p = "$path.hits[$i]"
            known("$p.a", h.a)
            if (h.b !in Limits.GAME_EDGES) known("$p.b", h.b)
            range("$p.points", h.points, 1, Limits.GAME_POINTS_MAX)
            if (h.actions.isEmpty() || h.actions.size > Limits.GAME_ACTIONS_MAX) err("$p.do", "rules", "A hit does 1 to ${Limits.GAME_ACTIONS_MAX} actions.")
            h.actions.forEach { a ->
                val target = when (a) {
                    HitAction.REMOVE_A, HitAction.BOUNCE_A -> h.a
                    HitAction.REMOVE_B, HitAction.BOUNCE_B -> h.b
                    else -> null
                }
                if (target != null && target in parts) err("$p.do", "rules", "\"$target\" is part of the player; it can't be removed or bounced. Use life, lose or reset.")
                if (target != null && target in Limits.GAME_EDGES) err("$p.do", "rules", "b is an edge here; it can't be removed or bounced.")
                if (a == HitAction.GROW && pl.tail == null) err("$p.do", "rules", "grow needs a player with a tail.")
            }
        }

        // Value rules
        if (r.whenRules.size > Limits.GAME_MAX_WHEN) err("$path.when", "rules", "At most ${Limits.GAME_MAX_WHEN} value rules.")
        r.whenRules.forEachIndexed { i, w ->
            val p = "$path.when[$i]"
            range("$p.at", w.at, 0, Limits.GAME_WHEN_AT_MAX)
            range("$p.points", w.points, 0, Limits.GAME_POINTS_MAX)
            if (w.actions.size > Limits.GAME_ACTIONS_MAX) err("$p.do", "rules", "A value rule does at most ${Limits.GAME_ACTIONS_MAX} actions.")
            w.actions.forEach { a ->
                if (a in setOf(HitAction.REMOVE_A, HitAction.REMOVE_B, HitAction.BOUNCE_A, HitAction.BOUNCE_B)) {
                    err("$p.do", "rules", "A value rule has no a or b; use score, grow, life, lose, win or reset.")
                }
                if (a == HitAction.GROW && pl.tail == null) err("$p.do", "rules", "grow needs a player with a tail.")
            }
            w.speed?.let { range("$p.speed", it, Limits.GAME_SPEED_MIN, Limits.GAME_SPEED_MAX) }
            if ((w.spawn == null) != (w.every == null)) err(p, "rules", "Give spawn and every together.")
            w.spawn?.let { if (it < 0 || it >= r.spawn.size) err("$p.spawn", "range", "spawn is an index into spawn: 0 to ${r.spawn.size - 1}.") }
            w.every?.let { range("$p.every", it, 0, Limits.GAME_SPAWN_EVERY_MAX) }
            if (w.actions.isEmpty() && w.speed == null && w.spawn == null) err(p, "rules", "A value rule needs do, speed or spawn and every.")
        }

        // Ending
        range("$path.lives", r.lives, 1, Limits.GAME_LIVES_MAX)
        range("$path.goal", r.goal, 0, Limits.GAME_GOAL_MAX)
        range("$path.scoreEvery", r.scoreEvery, 0, Limits.GAME_SPAWN_EVERY_MAX)
        range("$path.faster", r.faster, 0, Limits.GAME_GOAL_MAX)
        r.clear?.let { c ->
            known("$path.clear", c)
            if (c in ids && r.spawn.none { it.thing == c }) err("$path.clear", "rules", "Nothing spawns \"$c\", so the game would be won at once.")
        }
    }
}
