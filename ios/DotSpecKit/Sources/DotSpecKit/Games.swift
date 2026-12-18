import Foundation

// Swift copy of Games.kt: the same rules, the same random numbers and the same JSON, so a
// game behaves the same on every platform.

/// A button or swipe on a game node. `wait` lets time pass without input.
public enum GameMove: String, Codable, Sendable, CaseIterable {
    case up = "UP", down = "DOWN", left = "LEFT", right = "RIGHT", fire = "FIRE", wait = "WAIT"
}

/// A cell on the board, 0-based from the top left.
public struct GameCell: Codable, Hashable, Sendable {
    public var x: Int
    public var y: Int
    public init(_ x: Int, _ y: Int) { self.x = x; self.y = y }
}

/// Everything about one game in progress. Hosts keep it between taps and hand it back to the view.
public struct GameState: Codable, Equatable, Sendable {
    /// The built-in game, or nil for a v3 game played from rules.
    public var kind: GameKind?
    public var cols: Int
    public var rows: Int
    /// Random-number state; the same seed always plays out the same way.
    public var seed: Int64
    public var tick = 0
    public var score = 0
    public var best = 0
    public var over = false
    public var lives = 0
    /// Snake: head first.
    public var snake: [GameCell] = []
    /// Snake: the way it last moved, and the way it moves next.
    public var dir: GameMove = .right
    public var next: GameMove = .right
    public var food: GameCell?
    /// Shooter: the ship's column on the bottom row.
    public var ship = 0
    public var enemies: [GameCell] = []
    public var shots: [GameCell] = []
    // v3 rules games. snake holds the player: its head, then its tail.
    /// True when the game ended in a win.
    public var won = false
    /// Things on the board, in the order they appeared.
    public var ents: [GameEnt] = []
    /// Tail cells still to grow.
    public var grow = 0
    /// Which rules this state was started from (see `Games.matches`).
    public var sig: String?
    /// Value rules that have fired, one bit each.
    public var fired = 0
    /// Speed set by a value rule; 0 means the node's speed.
    public var speed = 0
    /// Spawn intervals changed by value rules, one per spawn; -1 keeps the rules' own.
    public var rates: [Int] = []

    public init(kind: GameKind?, cols: Int, rows: Int, seed: Int64, best: Int = 0) {
        self.kind = kind
        self.cols = cols
        self.rows = rows
        self.seed = seed
        self.best = best
    }

    enum CodingKeys: String, CodingKey {
        case kind, cols, rows, seed, tick, score, best, over, lives, snake, dir, next, food, ship, enemies, shots
        case won, ents, grow, sig, fired, speed, rates
    }

    // Kotlin leaves out fields that hold their default, so every field but the first four is optional.
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = try c.decodeIfPresent(GameKind.self, forKey: .kind)
        cols = try c.decode(Int.self, forKey: .cols)
        rows = try c.decode(Int.self, forKey: .rows)
        seed = try c.decode(Int64.self, forKey: .seed)
        tick = try c.decodeIfPresent(Int.self, forKey: .tick) ?? 0
        score = try c.decodeIfPresent(Int.self, forKey: .score) ?? 0
        best = try c.decodeIfPresent(Int.self, forKey: .best) ?? 0
        over = try c.decodeIfPresent(Bool.self, forKey: .over) ?? false
        lives = try c.decodeIfPresent(Int.self, forKey: .lives) ?? 0
        snake = try c.decodeIfPresent([GameCell].self, forKey: .snake) ?? []
        dir = try c.decodeIfPresent(GameMove.self, forKey: .dir) ?? .right
        next = try c.decodeIfPresent(GameMove.self, forKey: .next) ?? .right
        food = try c.decodeIfPresent(GameCell.self, forKey: .food)
        ship = try c.decodeIfPresent(Int.self, forKey: .ship) ?? 0
        enemies = try c.decodeIfPresent([GameCell].self, forKey: .enemies) ?? []
        shots = try c.decodeIfPresent([GameCell].self, forKey: .shots) ?? []
        won = try c.decodeIfPresent(Bool.self, forKey: .won) ?? false
        ents = try c.decodeIfPresent([GameEnt].self, forKey: .ents) ?? []
        grow = try c.decodeIfPresent(Int.self, forKey: .grow) ?? 0
        sig = try c.decodeIfPresent(String.self, forKey: .sig)
        fired = try c.decodeIfPresent(Int.self, forKey: .fired) ?? 0
        speed = try c.decodeIfPresent(Int.self, forKey: .speed) ?? 0
        rates = try c.decodeIfPresent([Int].self, forKey: .rates) ?? []
    }
}

/// v3: one thing on the board. t is its index in the rules' things.
public struct GameEnt: Codable, Hashable, Sendable {
    public var t: Int
    public var x: Int
    public var y: Int
    public var dx = 0
    public var dy = 0
    /// Where it was before its last move, to catch two things passing each other.
    public var px: Int
    public var py: Int
    public init(t: Int, x: Int, y: Int, dx: Int = 0, dy: Int = 0, px: Int? = nil, py: Int? = nil) {
        self.t = t; self.x = x; self.y = y; self.dx = dx; self.dy = dy; self.px = px ?? x; self.py = py ?? y
    }
    enum CodingKeys: String, CodingKey { case t, x, y, dx, dy, px, py }
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        t = try c.decode(Int.self, forKey: .t)
        x = try c.decode(Int.self, forKey: .x)
        y = try c.decode(Int.self, forKey: .y)
        dx = try c.decodeIfPresent(Int.self, forKey: .dx) ?? 0
        dy = try c.decodeIfPresent(Int.self, forKey: .dy) ?? 0
        px = try c.decodeIfPresent(Int.self, forKey: .px) ?? x
        py = try c.decodeIfPresent(Int.self, forKey: .py) ?? y
    }
}

/// How one palette entry of a game is drawn.
public struct GameSprite: Sendable, Equatable {
    public var color: String
    public var shape: CellShape
    public var opacity: Double = 1.0
}

/// What is drawn in one cell.
public enum GameCellKind: Int, Sendable {
    case empty = 0
    /// Snake body, or the ship's wings.
    case body = 1
    /// Snake head, or the ship.
    case head = 2
    /// Food, or an enemy.
    case target = 3
    /// A shot.
    case shot = 4
}

/// The rules of the games a game node plays. Pure functions: hosts call `steer` when a button is
/// pressed and `tick` to let time pass, or `step` (both at once) for one turn on a home screen.
public enum Games {
    /// The game node in this spec, if any (a spec has at most one).
    public static func find(_ spec: DotSpec) -> GameNode? {
        var found: GameNode?
        spec.root.walk { node, _ in
            if found == nil, case .game(let g) = node { found = g }
        }
        return found
    }

    /// A new game for `node`.
    public static func start(_ node: GameNode, seed: Int64 = 1, best: Int = 0) -> GameState {
        if let rules = node.rules { return GameEngine.start(rules, node.cols, node.rows, seed, best) }
        return start(kind: node.kind ?? .snake, cols: node.cols, rows: node.rows, seed: seed, best: best)
    }

    public static func start(kind: GameKind, cols: Int, rows: Int, seed: Int64 = 1, best: Int = 0) -> GameState {
        var s = GameState(kind: kind, cols: cols, rows: rows, seed: seed, best: best)
        switch kind {
        case .snake:
            let y = rows / 2, x = cols / 2
            let body = (0..<3).map { GameCell(mod(x - $0, cols), y) }
            let (food, next) = freeCell(s.seed, cols, rows, Set(body))
            s.snake = body
            s.food = food
            s.seed = next
        case .shooter:
            s.ship = cols / 2
            s.lives = 3
        }
        return s
    }

    /// True when `state` belongs to `node` (same game and board), so a host can keep using it.
    public static func matches(_ state: GameState, _ node: GameNode) -> Bool {
        guard state.cols == node.cols, state.rows == node.rows else { return false }
        guard let rules = node.rules else { return state.kind == (node.kind ?? .snake) }
        return state.kind == nil && state.sig == GameEngine.sig(rules) && state.ents.allSatisfy { rules.things.indices.contains($0.t) }
    }

    /// The buttons `node` shows, in order.
    public static func moves(_ node: GameNode) -> [GameMove] {
        if let rules = node.rules { return GameEngine.moves(rules) }
        return moves(node.kind ?? .snake)
    }

    /// One turn of `node`'s game: the move, then one tick. A finished game starts again.
    public static func step(_ state: GameState, _ node: GameNode, _ move: GameMove) -> GameState {
        guard let rules = node.rules else { return step(state, move) }
        return state.over ? GameEngine.restart(state, rules) : GameEngine.tick(GameEngine.steer(state, rules, move), rules)
    }

    /// A button press on `node`'s game without letting time pass. A finished game starts again.
    public static func steer(_ state: GameState, _ node: GameNode, _ move: GameMove) -> GameState {
        guard let rules = node.rules else { return steer(state, move) }
        return GameEngine.steer(state, rules, move)
    }

    /// Lets one unit of time pass in `node`'s game.
    public static func tick(_ state: GameState, _ node: GameNode) -> GameState {
        guard let rules = node.rules else { return tick(state) }
        return GameEngine.tick(state, rules)
    }

    /// How each palette entry of `node` is drawn; `paint` gives every cell's entry (1-based, 0 is empty).
    public static func palette(_ node: GameNode) -> [GameSprite] {
        guard let rules = node.rules else {
            return [
                GameSprite(color: node.color, shape: node.shape, opacity: 0.6), // body
                GameSprite(color: node.color, shape: node.shape), // head
                GameSprite(color: node.target, shape: node.shape), // target
                GameSprite(color: node.color, shape: node.shape), // shot
            ]
        }
        return rules.things.map {
            GameSprite(color: $0.color, shape: $0.shape ?? node.shape, opacity: min(max($0.opacity, Limits.gameOpacityMin), 1.0))
        }
    }

    /// The palette entry drawn in each cell, row by row: 0 is empty, n is palette(node)[n - 1].
    public static func paint(_ state: GameState, _ node: GameNode) -> [Int] {
        if let rules = node.rules { return GameEngine.cells(state, rules) }
        return cells(state).map(\.rawValue)
    }

    /// The short line under `node`'s board.
    public static func status(_ state: GameState, _ node: GameNode) -> String {
        guard let rules = node.rules else { return status(state) }
        if state.over && state.won { return "WIN \(state.score)" }
        if state.over { return "OVER \(state.score)" }
        if rules.lives > 1 { return "\(state.score) " + String(repeating: "+", count: min(max(state.lives, 0), Limits.gameLivesMax)) }
        return "\(state.score)"
    }

    /// Seconds between ticks of `node`'s game in apps, counting value rules and faster.
    public static func tickSeconds(_ state: GameState, _ node: GameNode) -> Double {
        guard let rules = node.rules else { return tickSeconds(node.speed) }
        let base = state.speed > 0 ? state.speed : node.speed
        let bonus = rules.faster > 0 ? state.score / rules.faster : 0
        return tickSeconds(min(max(base + bonus, Limits.gameSpeed.lowerBound), Limits.gameSpeed.upperBound))
    }

    /// The buttons a game shows, in order.
    public static func moves(_ kind: GameKind) -> [GameMove] {
        switch kind {
        case .snake: [.left, .up, .down, .right]
        case .shooter: [.left, .fire, .right]
        }
    }

    /// Seconds between ticks in apps, from the node's speed (1 slow, 10 fast).
    public static func tickSeconds(_ speed: Int) -> Double {
        Double(560 - min(max(speed, 1), 10) * 45) / 1000
    }

    /// One turn: the move, then one tick. A finished game starts again on any move.
    public static func step(_ state: GameState, _ move: GameMove) -> GameState {
        if state.kind == nil { return state }
        return state.over ? restart(state) : tick(steer(state, move))
    }

    /// Applies a button press without letting time pass. A finished game starts again.
    public static func steer(_ state: GameState, _ move: GameMove) -> GameState {
        guard let kind = state.kind else { return state }
        if state.over { return restart(state) }
        var s = state
        switch kind {
        case .snake:
            switch move {
            case .up, .down, .left, .right:
                if !(state.snake.count > 1 && move == opposite(state.dir)) { s.next = move }
            default: break
            }
        case .shooter:
            switch move {
            case .left: s.ship = max(state.ship - 1, 0)
            case .right: s.ship = min(state.ship + 1, state.cols - 1)
            case .fire:
                let shot = GameCell(state.ship, state.rows - 2)
                if !state.shots.contains(shot) { s.shots.append(shot) }
            default: break
            }
        }
        return s
    }

    /// Lets one unit of time pass.
    public static func tick(_ state: GameState) -> GameState {
        guard let kind = state.kind, !state.over else { return state }
        switch kind {
        case .snake: return tickSnake(state)
        case .shooter: return tickShooter(state)
        }
    }

    /// What to draw in each cell, row by row.
    public static func cells(_ state: GameState) -> [GameCellKind] {
        var out = [GameCellKind](repeating: .empty, count: state.cols * state.rows)
        func put(_ c: GameCell, _ kind: GameCellKind) {
            if c.x >= 0, c.x < state.cols, c.y >= 0, c.y < state.rows { out[c.y * state.cols + c.x] = kind }
        }
        switch state.kind {
        case nil: break
        case .snake:
            if let f = state.food { put(f, .target) }
            state.snake.dropFirst().forEach { put($0, .body) }
            if let h = state.snake.first { put(h, .head) }
        case .shooter:
            state.enemies.forEach { put($0, .target) }
            state.shots.forEach { put($0, .shot) }
            let y = state.rows - 1
            put(GameCell(state.ship - 1, y), .body)
            put(GameCell(state.ship + 1, y), .body)
            put(GameCell(state.ship, y), .head)
        }
        return out
    }

    /// The short line under the board: the score, or that the game is over.
    public static func status(_ state: GameState) -> String {
        if state.over { return "OVER \(state.score)" }
        if state.kind == .shooter { return "\(state.score) " + String(repeating: "+", count: min(max(state.lives, 0), 3)) }
        return "\(state.score)"
    }

    public static func encode(_ state: GameState) -> String {
        guard let data = try? JSONEncoder().encode(state) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    public static func decode(_ text: String?) -> GameState? {
        guard let text, let data = text.data(using: .utf8) else { return nil }
        return try? JSONDecoder().decode(GameState.self, from: data)
    }

    // MARK: rules

    private static func restart(_ state: GameState) -> GameState {
        start(kind: state.kind ?? .snake, cols: state.cols, rows: state.rows, seed: next(state.seed), best: max(state.best, state.score))
    }

    private static func tickSnake(_ s: GameState) -> GameState {
        var out = s
        let dir = s.next
        guard let head = s.snake.first else { return s }
        let (dx, dy) = delta(dir)
        let newHead = GameCell(mod(head.x + dx, s.cols), mod(head.y + dy, s.rows))
        let eats = newHead == s.food
        let body = eats ? s.snake : Array(s.snake.dropLast())
        out.dir = dir
        out.tick = s.tick + 1
        if body.contains(newHead) {
            out.over = true
            out.best = max(s.best, s.score)
            return out
        }
        let snake = [newHead] + body
        out.snake = snake
        if !eats { return out }
        let score = s.score + 1
        out.score = score
        if snake.count >= s.cols * s.rows {
            out.food = nil
            out.over = true
            out.best = max(s.best, score)
            return out
        }
        let (food, seed) = freeCell(s.seed, s.cols, s.rows, Set(snake))
        out.food = food
        out.seed = seed
        return out
    }

    private static func tickShooter(_ s: GameState) -> GameState {
        let tick = s.tick + 1
        var score = s.score
        var enemies = s.enemies
        // Shots fly up one row; anything they reach is destroyed.
        var shots = s.shots.map { GameCell($0.x, $0.y - 1) }.filter { $0.y >= 0 }
        func hits() {
            let hit = Set(shots.filter { enemies.contains($0) })
            if !hit.isEmpty {
                score += hit.count
                enemies = enemies.filter { !hit.contains($0) }
                shots = shots.filter { !hit.contains($0) }
            }
        }
        hits()
        // Enemies fall one row every second tick.
        var lives = s.lives
        if tick % 2 == 0 {
            let moved = enemies.map { GameCell($0.x, $0.y + 1) }
            // A shot just below an enemy meets it on the way down.
            let met = Set(moved.filter { shots.contains($0) })
            score += met.count
            shots = shots.filter { !met.contains($0) }
            let landed = moved.filter { !met.contains($0) && $0.y >= s.rows - 1 }
            lives -= landed.count
            enemies = moved.filter { !met.contains($0) && $0.y < s.rows - 1 }
        }
        // A new enemy every third tick, in the top row.
        var seed = s.seed
        if tick % 3 == 1 {
            let (x, next) = random(seed, s.cols)
            seed = next
            let e = GameCell(x, 0)
            if !enemies.contains(e) { enemies.append(e) }
        }
        hits()
        var out = s
        out.tick = tick
        out.score = score
        out.lives = max(lives, 0)
        out.enemies = enemies
        out.shots = shots
        out.seed = seed
        out.over = lives <= 0
        if out.over { out.best = max(s.best, score) }
        return out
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

    static func mod(_ a: Int, _ m: Int) -> Int { ((a % m) + m) % m }

    /// A random free cell, scanning forward from a random start so it always ends.
    private static func freeCell(_ seed: Int64, _ cols: Int, _ rows: Int, _ taken: Set<GameCell>) -> (GameCell?, Int64) {
        let total = cols * rows
        let (start, next) = random(seed, total)
        for i in 0..<total {
            let n = (start + i) % total
            let c = GameCell(n % cols, n / cols)
            if !taken.contains(c) { return (c, next) }
        }
        return (nil, next)
    }

    /// The next random-number state (a 64-bit linear congruential generator, as in Games.kt).
    public static func next(_ seed: Int64) -> Int64 {
        Int64(bitPattern: UInt64(bitPattern: seed) &* 6364136223846793005 &+ 1442695040888963407)
    }

    /// A number from 0 until `bound` and the new state.
    public static func random(_ seed: Int64, _ bound: Int) -> (Int, Int64) {
        let n = next(seed)
        return (Int((UInt64(bitPattern: n) >> 33) % UInt64(bound)), n)
    }
}
