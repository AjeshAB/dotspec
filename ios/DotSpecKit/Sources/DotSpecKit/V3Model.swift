import Foundation

// v3 types: tap actions, html nodes and game rules. Same names, defaults and strictness as
// DotSpec.kt; conformance/invalid.json and conformance/games.json check all three ports.

// MARK: Tap actions

/// What a tap does: open (the widget in the host app), sheet, app (another app) or none.
public enum TapKind: String, Codable, Sendable { case open, sheet, app, none }

/// One label and value in a tap sheet. Both may contain bindings.
public struct SheetRow: Codable, Sendable, Equatable {
    public var label: String
    public var value: String
    public init(label: String, value: String) { self.label = label; self.value = value }
    enum CodingKeys: String, CodingKey, CaseIterable { case label, value }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        label = try c.decode(String.self, forKey: .label)
        value = try c.decode(String.self, forKey: .value)
    }
}

/// v3: what a tap does. Never a web address.
public struct TapAction: Codable, Sendable, Equatable {
    public var kind: TapKind = .open
    public var title: String?
    public var text: String?
    public var rows: [SheetRow] = []
    /// app: Android package id, e.g. com.spotify.music.
    public var android: String?
    /// app: iOS URL scheme without ://, e.g. spotify.
    public var ios: String?

    public init(kind: TapKind = .open, title: String? = nil, text: String? = nil, rows: [SheetRow] = [], android: String? = nil, ios: String? = nil) {
        self.kind = kind; self.title = title; self.text = text; self.rows = rows; self.android = android; self.ios = ios
    }

    enum CodingKeys: String, CodingKey, CaseIterable { case kind = "do", title, text, rows, android, ios }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = try c.decodeIfPresent(TapKind.self, forKey: .kind) ?? .open
        title = try c.decodeIfPresent(String.self, forKey: .title)
        text = try c.decodeIfPresent(String.self, forKey: .text)
        rows = try c.decodeIfPresent([SheetRow].self, forKey: .rows) ?? []
        android = try c.decodeIfPresent(String.self, forKey: .android)
        ios = try c.decodeIfPresent(String.self, forKey: .ios)
    }
    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        if kind != .open { try c.encode(kind, forKey: .kind) }
        try c.encodeIfPresent(title, forKey: .title)
        try c.encodeIfPresent(text, forKey: .text)
        if !rows.isEmpty { try c.encode(rows, forKey: .rows) }
        try c.encodeIfPresent(android, forKey: .android)
        try c.encodeIfPresent(ios, forKey: .ios)
    }
}

// MARK: html

/// v3: a small web page (HTML, CSS and JS) that runs only inside the host app, offline and
/// sandboxed. Home screens show the host's snapshot of it (image key "html"), or label.
public struct HtmlNode: Decodable, Sendable {
    public var html: String
    public var css = ""
    public var js = ""
    public var height: Int?
    public var label: String?
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, html, css, js, height, label, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        html = try c.decode(String.self, forKey: .html)
        css = try c.decodeIfPresent(String.self, forKey: .css) ?? ""
        js = try c.decodeIfPresent(String.self, forKey: .js) ?? ""
        height = try c.decodeIfPresent(Int.self, forKey: .height)
        label = try c.decodeIfPresent(String.self, forKey: .label)
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

// MARK: Game rules

public enum GameDir: String, Decodable, Sendable { case up, down, left, right }
public enum GameControl: String, Decodable, Sendable { case steer, step }
public enum GameAxis: String, Decodable, Sendable { case both, x, y }
public enum GameEdge: String, Decodable, Sendable { case remove, wrap, bounce, stop, lose }
public enum SpawnAt: String, Decodable, Sendable { case random, top, bottom, left, right, cells, area }
public enum HitAction: String, Decodable, Sendable {
    case removeA = "remove_a", removeB = "remove_b", score, grow, life, lose, win
    case bounceA = "bounce_a", bounceB = "bounce_b", reset
}
public enum GameValue: String, Decodable, Sendable { case score, tick, lives, length }

public struct GameMotion: Decodable, Sendable {
    public var dx = 0
    public var dy = 0
    public var every = 1
    enum CodingKeys: String, CodingKey, CaseIterable { case dx, dy, every }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        dx = try c.decodeIfPresent(Int.self, forKey: .dx) ?? 0
        dy = try c.decodeIfPresent(Int.self, forKey: .dy) ?? 0
        every = try c.decodeIfPresent(Int.self, forKey: .every) ?? 1
    }
}

public struct GameThing: Decodable, Sendable {
    public var id: String
    public var color = "accent"
    public var shape: CellShape?
    public var opacity = 1.0
    public var move: GameMotion?
    public var edge: GameEdge = .remove
    enum CodingKeys: String, CodingKey, CaseIterable { case id, color, shape, opacity, move, edge }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        shape = try c.decodeIfPresent(CellShape.self, forKey: .shape)
        opacity = try c.decodeIfPresent(Double.self, forKey: .opacity) ?? 1.0
        move = try c.decodeIfPresent(GameMotion.self, forKey: .move)
        edge = try c.decodeIfPresent(GameEdge.self, forKey: .edge) ?? .remove
    }
}

public struct GameTail: Decodable, Sendable {
    public var thing: String
    public var length = 2
    enum CodingKeys: String, CodingKey, CaseIterable { case thing, length }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thing = try c.decode(String.self, forKey: .thing)
        length = try c.decodeIfPresent(Int.self, forKey: .length) ?? 2
    }
}

public struct GameBody: Decodable, Sendable {
    public var thing: String
    public var cells: [[Int]]
    enum CodingKeys: String, CodingKey, CaseIterable { case thing, cells }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thing = try c.decode(String.self, forKey: .thing)
        cells = try c.decode([[Int]].self, forKey: .cells)
    }
}

public struct GameFire: Decodable, Sendable {
    public var thing: String
    public var max = 3
    enum CodingKeys: String, CodingKey, CaseIterable { case thing, max }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thing = try c.decode(String.self, forKey: .thing)
        max = try c.decodeIfPresent(Int.self, forKey: .max) ?? 3
    }
}

public struct GamePlayer: Decodable, Sendable {
    public var thing: String
    public var x: Int?
    public var y: Int?
    public var control: GameControl = .steer
    public var dir: GameDir = .right
    public var every = 1
    public var axis: GameAxis = .both
    public var edge: GameEdge = .stop
    public var reverse = false
    public var tail: GameTail?
    public var body: GameBody?
    public var fire: GameFire?
    public var fall = 0
    public var jump = 1
    enum CodingKeys: String, CodingKey, CaseIterable { case thing, x, y, control, dir, every, axis, edge, reverse, tail, body, fire, fall, jump }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thing = try c.decode(String.self, forKey: .thing)
        x = try c.decodeIfPresent(Int.self, forKey: .x)
        y = try c.decodeIfPresent(Int.self, forKey: .y)
        control = try c.decodeIfPresent(GameControl.self, forKey: .control) ?? .steer
        dir = try c.decodeIfPresent(GameDir.self, forKey: .dir) ?? .right
        every = try c.decodeIfPresent(Int.self, forKey: .every) ?? 1
        axis = try c.decodeIfPresent(GameAxis.self, forKey: .axis) ?? .both
        edge = try c.decodeIfPresent(GameEdge.self, forKey: .edge) ?? .stop
        reverse = try c.decodeIfPresent(Bool.self, forKey: .reverse) ?? false
        tail = try c.decodeIfPresent(GameTail.self, forKey: .tail)
        body = try c.decodeIfPresent(GameBody.self, forKey: .body)
        fire = try c.decodeIfPresent(GameFire.self, forKey: .fire)
        fall = try c.decodeIfPresent(Int.self, forKey: .fall) ?? 0
        jump = try c.decodeIfPresent(Int.self, forKey: .jump) ?? 1
    }
}

public struct GameArea: Decodable, Sendable {
    public var x = 0
    public var y = 0
    public var w: Int
    public var h: Int
    enum CodingKeys: String, CodingKey, CaseIterable { case x, y, w, h }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        x = try c.decodeIfPresent(Int.self, forKey: .x) ?? 0
        y = try c.decodeIfPresent(Int.self, forKey: .y) ?? 0
        w = try c.decode(Int.self, forKey: .w)
        h = try c.decode(Int.self, forKey: .h)
    }
}

public struct GameSpawn: Decodable, Sendable {
    public var thing: String
    public var at: SpawnAt = .random
    public var start: Int?
    public var every = 0
    public var keep = 0
    public var max = Limits.gameMaxEntities
    public var cells: [[Int]]?
    public var area: GameArea?
    enum CodingKeys: String, CodingKey, CaseIterable { case thing, at, start, every, keep, max, cells, area }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thing = try c.decode(String.self, forKey: .thing)
        at = try c.decodeIfPresent(SpawnAt.self, forKey: .at) ?? .random
        start = try c.decodeIfPresent(Int.self, forKey: .start)
        every = try c.decodeIfPresent(Int.self, forKey: .every) ?? 0
        keep = try c.decodeIfPresent(Int.self, forKey: .keep) ?? 0
        max = try c.decodeIfPresent(Int.self, forKey: .max) ?? Limits.gameMaxEntities
        cells = try c.decodeIfPresent([[Int]].self, forKey: .cells)
        area = try c.decodeIfPresent(GameArea.self, forKey: .area)
    }
}

public struct GameHit: Decodable, Sendable {
    public var a: String
    public var b: String
    public var actions: [HitAction]
    public var points = 1
    enum CodingKeys: String, CodingKey, CaseIterable { case a, b, actions = "do", points }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        a = try c.decode(String.self, forKey: .a)
        b = try c.decode(String.self, forKey: .b)
        actions = try c.decode([HitAction].self, forKey: .actions)
        points = try c.decodeIfPresent(Int.self, forKey: .points) ?? 1
    }
}

/// A value rule: once value reaches at, do the actions and change the settings given. Fires once per game.
public struct GameWhen: Decodable, Sendable {
    public var value: GameValue
    public var at: Int
    public var actions: [HitAction] = []
    public var points = 1
    public var speed: Int?
    public var spawn: Int?
    public var every: Int?
    enum CodingKeys: String, CodingKey, CaseIterable { case value, at, actions = "do", points, speed, spawn, every }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(GameValue.self, forKey: .value)
        at = try c.decode(Int.self, forKey: .at)
        actions = try c.decodeIfPresent([HitAction].self, forKey: .actions) ?? []
        points = try c.decodeIfPresent(Int.self, forKey: .points) ?? 1
        speed = try c.decodeIfPresent(Int.self, forKey: .speed)
        spawn = try c.decodeIfPresent(Int.self, forKey: .spawn)
        every = try c.decodeIfPresent(Int.self, forKey: .every)
    }
}

/// v3: a whole game described as data.
public struct GameRules: Decodable, Sendable {
    public var things: [GameThing]
    public var player: GamePlayer
    public var spawn: [GameSpawn] = []
    public var hits: [GameHit] = []
    public var lives = 1
    public var goal = 0
    public var clear: String?
    public var scoreEvery = 0
    public var faster = 0
    public var whenRules: [GameWhen] = []
    enum CodingKeys: String, CodingKey, CaseIterable { case things, player, spawn, hits, lives, goal, clear, scoreEvery, faster, whenRules = "when" }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        things = try c.decode([GameThing].self, forKey: .things)
        player = try c.decode(GamePlayer.self, forKey: .player)
        spawn = try c.decodeIfPresent([GameSpawn].self, forKey: .spawn) ?? []
        hits = try c.decodeIfPresent([GameHit].self, forKey: .hits) ?? []
        lives = try c.decodeIfPresent(Int.self, forKey: .lives) ?? 1
        goal = try c.decodeIfPresent(Int.self, forKey: .goal) ?? 0
        clear = try c.decodeIfPresent(String.self, forKey: .clear)
        scoreEvery = try c.decodeIfPresent(Int.self, forKey: .scoreEvery) ?? 0
        faster = try c.decodeIfPresent(Int.self, forKey: .faster) ?? 0
        whenRules = try c.decodeIfPresent([GameWhen].self, forKey: .whenRules) ?? []
    }
}
