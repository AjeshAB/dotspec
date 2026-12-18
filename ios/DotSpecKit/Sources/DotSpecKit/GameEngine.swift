import Foundation

/// Plays v3 games described by `GameRules`. A line-by-line copy of GameEngine.kt: the same
/// order of steps, the same random numbers and the same results. conformance/games.json replays
/// the same moves on every platform and compares the states.
enum GameEngine {
    static func sig(_ r: GameRules) -> String {
        r.things.map(\.id).joined(separator: ",") + "|\(r.spawn.count)|\(r.hits.count)|\(r.whenRules.count)"
    }

    static func moves(_ r: GameRules) -> [GameMove] {
        let dirs: [GameMove]
        switch r.player.axis {
        case .both: dirs = [.left, .up, .down, .right]
        case .x: dirs = [.left, .right]
        case .y: dirs = [.up, .down]
        }
        if r.player.fire == nil { return dirs }
        let mid = dirs.count / 2
        return Array(dirs.prefix(mid)) + [.fire] + Array(dirs.dropFirst(mid))
    }

    static func start(_ r: GameRules, _ cols: Int, _ rows: Int, _ seed: Int64, _ best: Int) -> GameState {
        var base = GameState(kind: nil, cols: cols, rows: rows, seed: seed, best: best)
        base.lives = r.lives
        base.sig = sig(r)
        let w = W(base, r)
        w.placePlayer()
        for (i, sp) in r.spawn.enumerated() { w.spawnStart(i, sp) }
        return w.done()
    }

    static func restart(_ s: GameState, _ r: GameRules) -> GameState {
        start(r, s.cols, s.rows, Games.next(s.seed), max(s.best, s.score))
    }

    static func steer(_ s: GameState, _ r: GameRules, _ move: GameMove) -> GameState {
        if s.over { return restart(s, r) }
        let w = W(s, r)
        let p = r.player
        switch move {
        case .up, .down, .left, .right:
            let allowed: Bool
            switch p.axis {
            case .both: allowed = true
            case .x: allowed = move == .left || move == .right
            case .y: allowed = move == .up || move == .down
            }
            if !allowed { return s }
            switch p.control {
            case .steer:
                let back = move == opposite(w.dir)
                if back && (w.snake.count > 1 || !p.reverse) { return s }
                w.next = move
                return w.done()
            case .step:
                let n = move == .up ? p.jump : 1
                let (dx, dy) = delta(move)
                for _ in 0..<n where !w.over && !w.resetNow { w.movePlayer(dx, dy) }
            }
        case .fire:
            guard let f = p.fire else { return s }
            let t = w.index(f.thing)
            guard t >= 0, let m = r.things[t].move else { return s }
            if w.ents.filter({ $0.alive && $0.t == t }).count >= f.max { return s }
            guard let head = w.snake.first else { return s }
            let x = head.x + m.dx, y = head.y + m.dy
            if !(0..<w.cols).contains(x) || !(0..<w.rows).contains(y) { return s }
            if w.ents.filter({ $0.alive }).count >= Limits.gameMaxEntities { return s }
            w.ents.append(w.newEnt(t, x, y))
        case .wait:
            return s
        }
        w.resolve()
        if !w.over { w.keepAll() }
        w.values()
        w.checkEnd()
        return w.done()
    }

    static func tick(_ s: GameState, _ r: GameRules) -> GameState {
        if s.over { return s }
        let w = W(s, r)
        w.tick += 1
        let p = r.player
        if p.control == .steer && w.tick % p.every == 0 {
            w.dir = w.next
            let (dx, dy) = delta(w.dir)
            w.movePlayer(dx, dy)
        }
        if !w.over && !w.resetNow && p.fall > 0 && w.tick % p.fall == 0 { w.movePlayer(0, 1) }
        w.resetNow = false
        if !w.over { w.moveThings() }
        if !w.over { w.spawnTick() }
        if !w.over { w.resolve() }
        if !w.over { w.keepAll() }
        if !w.over && r.scoreEvery > 0 && w.tick % r.scoreEvery == 0 { w.score += 1 }
        if !w.over { w.values() }
        if !w.over { w.checkEnd() }
        return w.done()
    }

    /// What to draw in each cell: 0 empty, n is thing n - 1. The player is drawn on top.
    static func cells(_ s: GameState, _ r: GameRules) -> [Int] {
        var out = [Int](repeating: 0, count: s.cols * s.rows)
        func put(_ x: Int, _ y: Int, _ t: Int) {
            if x >= 0, x < s.cols, y >= 0, y < s.rows, t >= 0 { out[y * s.cols + x] = t + 1 }
        }
        func idx(_ id: String) -> Int { r.things.firstIndex { $0.id == id } ?? -1 }
        for e in s.ents { put(e.x, e.y, e.t) }
        let tail = r.player.tail.map { idx($0.thing) } ?? -1
        for c in s.snake.dropFirst() { put(c.x, c.y, tail) }
        guard let h = s.snake.first else { return out }
        if let b = r.player.body {
            let t = idx(b.thing)
            for c in b.cells where c.count == 2 { put(h.x + c[0], h.y + c[1], t) }
        }
        put(h.x, h.y, idx(r.player.thing))
        return out
    }

    // MARK: working state

    private final class E {
        var t: Int, x: Int, y: Int, dx: Int, dy: Int, px: Int, py: Int
        var alive = true
        init(_ t: Int, _ x: Int, _ y: Int, _ dx: Int, _ dy: Int, _ px: Int, _ py: Int) {
            self.t = t; self.x = x; self.y = y; self.dx = dx; self.dy = dy; self.px = px; self.py = py
        }
    }

    /// One part of the board that hits look at.
    private final class Actor {
        let t: Int, x: Int, y: Int
        let ent: E?
        init(_ t: Int, _ x: Int, _ y: Int, _ ent: E?) { self.t = t; self.x = x; self.y = y; self.ent = ent }
    }

    private final class W {
        let s: GameState
        let r: GameRules
        let cols: Int
        let rows: Int
        var seed: Int64
        var tick: Int
        var score: Int
        var best: Int
        var over: Bool
        var won: Bool
        var lives: Int
        var snake: [GameCell]
        var dir: GameMove
        var next: GameMove
        var grow: Int
        var fired: Int
        var speed: Int
        var rates: [Int]
        var ents: [E]
        /// Set by a reset action, so a move that was under way stops.
        var resetNow = false
        var head = -1
        var tailT = -1
        var bodyT = -1

        init(_ s: GameState, _ r: GameRules) {
            self.s = s
            self.r = r
            cols = s.cols
            rows = s.rows
            seed = s.seed
            tick = s.tick
            score = s.score
            best = s.best
            over = s.over
            won = s.won
            lives = s.lives
            snake = s.snake
            dir = s.dir
            next = s.next
            grow = s.grow
            fired = s.fired
            speed = s.speed
            rates = s.rates.count == r.spawn.count ? s.rates : [Int](repeating: -1, count: r.spawn.count)
            ents = s.ents.map { E($0.t, $0.x, $0.y, $0.dx, $0.dy, $0.px, $0.py) }
            head = index(r.player.thing)
            tailT = r.player.tail.map { index($0.thing) } ?? -1
            bodyT = r.player.body.map { index($0.thing) } ?? -1
        }

        func index(_ id: String) -> Int { r.things.firstIndex { $0.id == id } ?? -1 }

        func newEnt(_ t: Int, _ x: Int, _ y: Int) -> E {
            let m = r.things[t].move
            return E(t, x, y, m?.dx ?? 0, m?.dy ?? 0, x, y)
        }

        func bodyCells() -> [(Int, Int)] {
            guard let b = r.player.body, let h = snake.first else { return [] }
            return b.cells.compactMap { c in
                guard c.count == 2 else { return nil }
                let x = h.x + c[0], y = h.y + c[1]
                return x >= 0 && x < cols && y >= 0 && y < rows ? (x, y) : nil
            }
        }

        func occupied() -> Set<Int> {
            var out = Set<Int>()
            for e in ents where e.alive { out.insert(e.y * cols + e.x) }
            for c in snake { out.insert(c.y * cols + c.x) }
            for (x, y) in bodyCells() { out.insert(y * cols + x) }
            return out
        }

        // MARK: the player

        func startCells() -> [GameCell] {
            let p = r.player
            let hx = min(max(norm(p.x ?? (cols / 2), cols), 0), cols - 1)
            let hy = min(max(norm(p.y ?? (rows / 2), rows), 0), rows - 1)
            let (dx, dy) = delta(toMove(p.dir))
            let n = p.tail?.length ?? 0
            return (0...n).map { i in GameCell(Games.mod(hx - i * dx, cols), Games.mod(hy - i * dy, rows)) }
        }

        func placePlayer() {
            snake = startCells()
            dir = toMove(r.player.dir)
            next = dir
            grow = 0
        }

        func movePlayer(_ dx: Int, _ dy: Int) {
            guard let h = snake.first else { return }
            var nx = h.x + dx
            var ny = h.y + dy
            if let side = side(nx, ny) {
                edgeHits(head, side, nil)
                if over || resetNow { return }
                switch r.player.edge {
                case .wrap:
                    nx = Games.mod(nx, cols)
                    ny = Games.mod(ny, rows)
                case .lose:
                    lose()
                    return
                default:
                    return
                }
            }
            let cell = GameCell(nx, ny)
            if r.player.tail == nil {
                snake = [cell]
            } else if grow > 0 {
                grow -= 1
                snake = [cell] + snake
            } else {
                snake = [cell] + snake.dropLast()
            }
        }

        // MARK: things

        func moveThings() {
            for e in ents { e.px = e.x; e.py = e.y }
            for e in Array(ents) {
                if !e.alive || over { continue }
                let th = r.things[e.t]
                guard let m = th.move else { continue }
                if tick % m.every != 0 || (e.dx == 0 && e.dy == 0) { continue }
                var nx = e.x + e.dx
                var ny = e.y + e.dy
                if let side = side(nx, ny) {
                    edgeHits(e.t, side, e)
                    if !e.alive || over { continue }
                    switch th.edge {
                    case .wrap:
                        nx = Games.mod(nx, cols)
                        ny = Games.mod(ny, rows)
                    case .bounce:
                        if !(0..<cols).contains(nx) { e.dx = -e.dx }
                        if !(0..<rows).contains(ny) { e.dy = -e.dy }
                        nx = e.x + e.dx
                        ny = e.y + e.dy
                        if self.side(nx, ny) != nil { nx = e.x; ny = e.y }
                    case .stop:
                        nx = e.x
                        ny = e.y
                    default:
                        e.alive = false
                        continue
                    }
                }
                e.x = nx
                e.y = ny
            }
        }

        // MARK: spawns

        func candidates(_ sp: GameSpawn) -> [Int] {
            switch sp.at {
            case .random: return Array(0..<(cols * rows))
            case .top: return Array(0..<cols)
            case .bottom: return (0..<cols).map { (rows - 1) * cols + $0 }
            case .left: return (0..<rows).map { $0 * cols }
            case .right: return (0..<rows).map { $0 * cols + cols - 1 }
            case .cells:
                return (sp.cells ?? []).filter { $0.count == 2 }
                    .map { norm($0[1], rows) * cols + norm($0[0], cols) }
                    .filter { $0 >= 0 && $0 < cols * rows }
            case .area:
                guard let a = sp.area else { return [] }
                let x0 = norm(a.x, cols), y0 = norm(a.y, rows)
                var out: [Int] = []
                var y = y0
                while y < min(rows, y0 + a.h) {
                    var x = x0
                    while x < min(cols, x0 + a.w) { out.append(y * cols + x); x += 1 }
                    y += 1
                }
                return out
            }
        }

        func count(_ t: Int) -> Int { ents.filter { $0.alive && $0.t == t }.count }

        func roomFor(_ sp: GameSpawn, _ t: Int) -> Bool {
            count(t) < sp.max && ents.filter(\.alive).count < Limits.gameMaxEntities
        }

        /// One thing at a random free candidate cell. Uses one random number even when none is free.
        @discardableResult
        func spawnOne(_ sp: GameSpawn, _ t: Int) -> Bool {
            let c = candidates(sp)
            if c.isEmpty { return false }
            let (start, nextSeed) = Games.random(seed, c.count)
            seed = nextSeed
            let taken = occupied()
            for i in 0..<c.count {
                let n = c[(start + i) % c.count]
                if !taken.contains(n) {
                    ents.append(newEnt(t, n % cols, n / cols))
                    return true
                }
            }
            return false
        }

        func keepUp(_ sp: GameSpawn, _ t: Int) {
            var guardCount = 0
            while count(t) < sp.keep && roomFor(sp, t) && guardCount < Limits.gameKeepMax {
                guardCount += 1
                if !spawnOne(sp, t) { break }
            }
        }

        func spawnStart(_ i: Int, _ sp: GameSpawn) {
            let t = index(sp.thing)
            if t < 0 { return }
            if sp.at == .cells || sp.at == .area {
                let c = candidates(sp)
                var left = sp.start ?? c.count
                var taken = occupied()
                for n in c {
                    if left <= 0 || !roomFor(sp, t) { break }
                    if taken.contains(n) { continue }
                    ents.append(newEnt(t, n % cols, n / cols))
                    taken.insert(n)
                    left -= 1
                }
            } else {
                for _ in 0..<(sp.start ?? 0) where roomFor(sp, t) { spawnOne(sp, t) }
            }
            keepUp(sp, t)
        }

        /// Tops up every spawn with keep, after hits have removed things.
        func keepAll() {
            for sp in r.spawn {
                let t = index(sp.thing)
                if t >= 0 { keepUp(sp, t) }
            }
        }

        func spawnTick() {
            for (i, sp) in r.spawn.enumerated() {
                let t = index(sp.thing)
                if t < 0 { continue }
                let rate = i < rates.count ? rates[i] : -1
                let every = rate >= 0 ? rate : sp.every
                if every > 0 && tick % every == 0 && roomFor(sp, t) { spawnOne(sp, t) }
                keepUp(sp, t)
            }
        }

        // MARK: hits

        func actors() -> [Actor] {
            var out: [Actor] = []
            for e in ents where e.alive { out.append(Actor(e.t, e.x, e.y, e)) }
            if let h = snake.first { out.append(Actor(head, h.x, h.y, nil)) }
            if bodyT >= 0 { for (x, y) in bodyCells() { out.append(Actor(bodyT, x, y, nil)) } }
            if tailT >= 0 { for c in snake.dropFirst() { out.append(Actor(tailT, c.x, c.y, nil)) } }
            return out
        }

        func meet(_ a: Actor, _ b: Actor) -> Bool {
            if a.x == b.x && a.y == b.y { return true }
            guard let ea = a.ent, let eb = b.ent else { return false }
            return ea.px == eb.x && ea.py == eb.y && eb.px == ea.x && eb.py == ea.y && (ea.px != ea.x || ea.py != ea.y)
        }

        func resolve() {
            for h in r.hits {
                if over { return }
                if Limits.gameEdges.contains(h.b) { continue }
                let ai = index(h.a), bi = index(h.b)
                if ai < 0 || bi < 0 { continue }
                let all = actors()
                let aa = all.filter { $0.t == ai }
                let bb = all.filter { $0.t == bi }
                resetNow = false
                outer: for (i, a) in aa.enumerated() {
                    for (j, b) in bb.enumerated() {
                        if ai == bi && j <= i { continue }
                        if a === b { continue }
                        if a.ent?.alive == false { break }
                        if b.ent?.alive == false { continue }
                        if !meet(a, b) { continue }
                        apply(h.actions, h.points, a.ent, b.ent)
                        if over || resetNow { break outer }
                    }
                }
                resetNow = false
            }
        }

        func edgeHits(_ t: Int, _ side: String, _ e: E?) {
            for h in r.hits {
                if h.b != side || index(h.a) != t { continue }
                apply(h.actions, h.points, e, nil)
                if over || resetNow || e?.alive == false { return }
            }
        }

        func apply(_ actions: [HitAction], _ points: Int, _ a: E?, _ b: E?) {
            for act in actions {
                switch act {
                case .removeA: a?.alive = false
                case .removeB: b?.alive = false
                case .score: score += points
                case .grow: if r.player.tail != nil { grow += 1 }
                case .life:
                    lives -= 1
                    if lives <= 0 { lose() }
                case .lose: lose()
                case .win:
                    over = true
                    won = true
                case .bounceA: if let a { bounce(a) }
                case .bounceB: if let b { bounce(b) }
                case .reset:
                    placePlayer()
                    resetNow = true
                }
            }
        }

        func bounce(_ e: E) {
            if e.dy != 0 { e.dy = -e.dy } else { e.dx = -e.dx }
            e.x = e.px
            e.y = e.py
        }

        func lose() {
            over = true
            won = false
            lives = max(lives, 0)
        }

        // MARK: value rules and the end

        func values() {
            for (i, w) in r.whenRules.enumerated() {
                if over || fired & (1 << i) != 0 { continue }
                let v: Int
                switch w.value {
                case .score: v = score
                case .tick: v = tick
                case .lives: v = lives
                case .length: v = snake.count - 1
                }
                let reached = w.value == .lives ? v <= w.at : v >= w.at
                if !reached { continue }
                fired |= 1 << i
                if let sp = w.speed { speed = sp }
                if let sp = w.spawn, let every = w.every, sp >= 0, sp < rates.count { rates[sp] = every }
                apply(w.actions, w.points, nil, nil)
                resetNow = false
            }
        }

        func checkEnd() {
            if over { return }
            if r.goal > 0 && score >= r.goal {
                over = true; won = true
            } else if let c = r.clear, index(c) >= 0, count(index(c)) == 0 {
                over = true; won = true
            } else if snake.count + bodyCells().count >= cols * rows {
                over = true; won = true
            }
        }

        func side(_ x: Int, _ y: Int) -> String? {
            if y < 0 { return "top" }
            if y >= rows { return "bottom" }
            if x < 0 { return "left" }
            if x >= cols { return "right" }
            return nil
        }

        func done() -> GameState {
            var out = s
            out.seed = seed
            out.tick = tick
            out.score = score
            out.over = over
            out.won = won
            out.lives = lives
            out.best = over ? max(best, score) : best
            out.snake = snake
            out.dir = dir
            out.next = next
            out.grow = grow
            out.fired = fired
            out.speed = speed
            out.rates = rates.allSatisfy { $0 < 0 } ? [] : rates
            out.ents = ents.filter(\.alive).map { GameEnt(t: $0.t, x: $0.x, y: $0.y, dx: $0.dx, dy: $0.dy, px: $0.px, py: $0.py) }
            return out
        }
    }

    private static func toMove(_ d: GameDir) -> GameMove {
        switch d {
        case .up: .up
        case .down: .down
        case .left: .left
        case .right: .right
        }
    }

    private static func delta(_ m: GameMove) -> (Int, Int) {
        switch m {
        case .up: (0, -1)
        case .down: (0, 1)
        case .left: (-1, 0)
        case .right: (1, 0)
        default: (0, 0)
        }
    }

    private static func opposite(_ m: GameMove) -> GameMove {
        switch m {
        case .up: .down
        case .down: .up
        case .left: .right
        case .right: .left
        default: m
        }
    }

    private static func norm(_ v: Int, _ n: Int) -> Int { v < 0 ? n + v : v }
}
