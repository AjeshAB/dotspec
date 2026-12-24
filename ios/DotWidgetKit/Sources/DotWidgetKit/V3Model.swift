import Foundation

// v3 tap actions. Same names, defaults and strictness as DotWidgetSpec.kt; conformance/invalid.json
// checks all three ports.

// MARK: Tap actions

/// What a tap does: open (the widget in the host app), sheet, app (another app) or none.
/// action runs one of the widget's JavaScript actions.
public enum TapKind: String, Codable, Sendable { case open, sheet, app, none, action }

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
    /// action: the widget's action to run.
    public var name: String?
    /// action: its arguments, a JSON object as text.
    public var args: String?

    public init(kind: TapKind = .open, title: String? = nil, text: String? = nil, rows: [SheetRow] = [], android: String? = nil, ios: String? = nil, name: String? = nil, args: String? = nil) {
        self.kind = kind; self.title = title; self.text = text; self.rows = rows; self.android = android; self.ios = ios
        self.name = name; self.args = args
    }

    enum CodingKeys: String, CodingKey, CaseIterable { case kind = "do", title, text, rows, android, ios, name, args }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = try c.decodeIfPresent(TapKind.self, forKey: .kind) ?? .open
        title = try c.decodeIfPresent(String.self, forKey: .title)
        text = try c.decodeIfPresent(String.self, forKey: .text)
        rows = try c.decodeIfPresent([SheetRow].self, forKey: .rows) ?? []
        android = try c.decodeIfPresent(String.self, forKey: .android)
        ios = try c.decodeIfPresent(String.self, forKey: .ios)
        name = try c.decodeIfPresent(String.self, forKey: .name)
        args = try c.decodeIfPresent(String.self, forKey: .args)
    }
    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        if kind != .open { try c.encode(kind, forKey: .kind) }
        try c.encodeIfPresent(title, forKey: .title)
        try c.encodeIfPresent(text, forKey: .text)
        if !rows.isEmpty { try c.encode(rows, forKey: .rows) }
        try c.encodeIfPresent(android, forKey: .android)
        try c.encodeIfPresent(ios, forKey: .ios)
        try c.encodeIfPresent(name, forKey: .name)
        try c.encodeIfPresent(args, forKey: .args)
    }
}

