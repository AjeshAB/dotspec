import Foundation

// Swift port of kotlin/dotspec-core DotSpec.kt. Decoding is strict, like the Kotlin and Rust
// parsers: unknown keys, unknown node types and missing required fields are errors.
// The same samples/ and conformance/invalid.json files test all three.

public enum Limits {
    public static let version = 1
    public static let maxDepth = 6
    public static let maxNodes = 30
    public static let maxChildren = 10
    public static let maxDataSources = 4
    public static let paddingMax = 32
    public static let gapMax = 24
    public static let radiusMax = 32
    public static let spacerMax = 48
    public static let textMaxLen = 120
    public static let labelMaxLen = 40
    public static let clockLabelMaxLen = 24
    public static let maxLines = 1...4
    public static let icon = 12...64
    public static let ring = 16...160
    public static let thickness = 2...16
    public static let shapeSize = 1...64
    public static let rect = 1...320
    public static let minContrast = 3.0
}

public struct DotSpec: Decodable, Sendable {
    public var v: Int
    public var size: WidgetSize
    public var theme: Theme
    /// Data sources. Order is not guaranteed (JSONDecoder does not keep key order).
    public var data: [(key: String, source: DataSource)]
    public var root: Node

    enum CodingKeys: String, CodingKey, CaseIterable { case v, size, theme, data, root }

    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        v = try c.decodeIfPresent(Int.self, forKey: .v) ?? Limits.version
        size = try c.decode(WidgetSize.self, forKey: .size)
        theme = try c.decodeIfPresent(Theme.self, forKey: .theme) ?? Theme()
        if c.contains(.data), try !c.decodeNil(forKey: .data) {
            let dc = try c.nestedContainer(keyedBy: AnyKey.self, forKey: .data)
            data = try dc.allKeys.map { ($0.stringValue, try dc.decode(DataSource.self, forKey: $0)) }
        } else {
            data = []
        }
        root = try c.decode(Node.self, forKey: .root)
    }

    public func source(_ key: String) -> DataSource? { data.first { $0.key == key }?.source }

    public static func parse(_ json: Data) throws -> DotSpec { try JSONDecoder().decode(DotSpec.self, from: json) }
    public static func parse(_ json: String) throws -> DotSpec { try parse(Data(json.utf8)) }
}

public enum WidgetSize: String, Decodable, CaseIterable, Sendable {
    case small, medium, large
    public var columns: Int { self == .small ? 2 : 4 }
    public var rows: Int { self == .large ? 4 : 2 }
}

public struct Theme: Decodable, Sendable, Equatable {
    public var bg = "#101014"
    public var fg = "#F5F5F0"
    public var accent = "#FF4D2E"
    public var muted = "#8A8A90"
    public var font: FontToken = .sans
    public var radius = 24

    public init() {}
    enum CodingKeys: String, CodingKey, CaseIterable { case bg, fg, accent, muted, font, radius }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        bg = try c.decodeIfPresent(String.self, forKey: .bg) ?? bg
        fg = try c.decodeIfPresent(String.self, forKey: .fg) ?? fg
        accent = try c.decodeIfPresent(String.self, forKey: .accent) ?? accent
        muted = try c.decodeIfPresent(String.self, forKey: .muted) ?? muted
        font = try c.decodeIfPresent(FontToken.self, forKey: .font) ?? font
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? radius
    }
}

public enum FontToken: String, Decodable, Sendable {
    case sans, serif, mono, condensed
    case malayalam = "noto_sans_malayalam"
    case devanagari = "noto_sans_devanagari"
    case tamil = "noto_sans_tamil"
}

public enum TextStyleToken: String, Decodable, Sendable {
    case display, headline, title, body, caption, label
    public var size: Double {
        switch self { case .display: 44; case .headline: 28; case .title: 20; case .body: 15; case .caption: 12; case .label: 11 }
    }
    public var weight: Int {
        switch self { case .display: 300; case .headline: 500; case .title: 600; case .body: 400; case .caption: 500; case .label: 700 }
    }
}

public enum Align: String, Decodable, Sendable { case start, center, end }

public enum StackAlign: String, Decodable, Sendable {
    case topStart = "top_start", top, topEnd = "top_end", start, center, end
    case bottomStart = "bottom_start", bottom, bottomEnd = "bottom_end"
    public var horizontal: Align {
        switch self {
        case .topStart, .start, .bottomStart: .start
        case .top, .center, .bottom: .center
        case .topEnd, .end, .bottomEnd: .end
        }
    }
    public var vertical: Align {
        switch self {
        case .topStart, .top, .topEnd: .start
        case .start, .center, .end: .center
        case .bottomStart, .bottom, .bottomEnd: .end
        }
    }
}

public enum ProgressKind: String, Decodable, Sendable { case bar, ring }
public enum ShapeKind: String, Decodable, Sendable { case dot, line, rect }

// MARK: Data sources

public enum DataSource: Decodable, Sendable {
    case countdown(CountdownSource)
    case clock(ClockSource)

    enum Tag: String, CodingKey { case source }
    public init(from decoder: Decoder) throws {
        let tag = try decoder.container(keyedBy: Tag.self).decode(String.self, forKey: .source)
        switch tag {
        case "countdown": self = .countdown(try CountdownSource(from: decoder))
        case "clock": self = .clock(try ClockSource(from: decoder))
        default: throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: "Unknown data source \"\(tag)\""))
        }
    }
}

public struct CountdownSource: Decodable, Sendable {
    public var to: String
    public var from: String?
    public var label: String?
    enum CodingKeys: String, CodingKey, CaseIterable { case source, to, from, label }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        to = try c.decode(String.self, forKey: .to)
        from = try c.decodeIfPresent(String.self, forKey: .from)
        label = try c.decodeIfPresent(String.self, forKey: .label)
    }
}

public struct ClockSource: Decodable, Sendable {
    public var tz: String
    public var label: String?
    enum CodingKeys: String, CodingKey, CaseIterable { case source, tz, label }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        tz = try c.decode(String.self, forKey: .tz)
        label = try c.decodeIfPresent(String.self, forKey: .label)
    }
}

// MARK: Nodes

public indirect enum Node: Decodable, Sendable {
    case column(Container)
    case row(Container)
    case stack(Container)
    case spacer(SpacerNode)
    case text(TextNode)
    case icon(IconNode)
    case progress(ProgressNode)
    case shape(ShapeNode)

    enum Tag: String, CodingKey { case type }
    public init(from decoder: Decoder) throws {
        let type = try decoder.container(keyedBy: Tag.self).decode(String.self, forKey: .type)
        switch type {
        case "column": self = .column(try Container(from: decoder, kind: .column))
        case "row": self = .row(try Container(from: decoder, kind: .row))
        case "stack": self = .stack(try Container(from: decoder, kind: .stack))
        case "spacer": self = .spacer(try SpacerNode(from: decoder))
        case "text": self = .text(try TextNode(from: decoder))
        case "icon": self = .icon(try IconNode(from: decoder))
        case "progress": self = .progress(try ProgressNode(from: decoder))
        case "shape": self = .shape(try ShapeNode(from: decoder))
        default: throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: "Unknown node type \"\(type)\""))
        }
    }

    public var container: Container? {
        switch self { case .column(let c), .row(let c), .stack(let c): c; default: nil }
    }

    public var grow: Bool {
        switch self {
        case .column(let n), .row(let n), .stack(let n): n.grow
        case .spacer(let n): n.grow
        case .text(let n): n.grow
        case .icon(let n): n.grow
        case .progress(let n): n.grow
        case .shape(let n): n.grow
        }
    }

    public var fill: Bool {
        switch self {
        case .column(let n), .row(let n), .stack(let n): n.fill
        case .spacer(let n): n.fill
        case .text(let n): n.fill
        case .icon(let n): n.fill
        case .progress(let n): n.fill
        case .shape(let n): n.fill
        }
    }

    /// Depth-first walk, root depth 1.
    public func walk(depth: Int = 1, _ visit: (Node, Int) -> Void) {
        visit(self, depth)
        container?.children.forEach { $0.walk(depth: depth + 1, visit) }
    }
}

/// column, row and stack share one shape. gap/arrange apply to column and row,
/// stackAlign to stack; the decoder rejects fields that don't belong to the type.
public struct Container: Sendable {
    public enum Kind: Sendable { case column, row, stack }
    public var kind: Kind
    public var children: [Node]
    public var padding = 0
    public var gap = 0
    public var align: Align
    public var arrange: Align = .start
    public var stackAlign: StackAlign = .center
    public var bg: String?
    public var radius = 0
    public var grow = false
    public var fill = false

    enum CodingKeys: String, CodingKey, CaseIterable { case type, children, padding, gap, align, arrange, bg, radius, grow, fill }
    enum StackKeys: String, CodingKey, CaseIterable { case type, children, padding, align, bg, radius, grow, fill }

    init(from decoder: Decoder, kind: Kind) throws {
        self.kind = kind
        if kind == .stack { try checkKeys(decoder, StackKeys.self) } else { try checkKeys(decoder, CodingKeys.self) }
        let c = try decoder.container(keyedBy: CodingKeys.self)
        children = try c.decode([Node].self, forKey: .children)
        padding = try c.decodeIfPresent(Int.self, forKey: .padding) ?? 0
        bg = try c.decodeIfPresent(String.self, forKey: .bg)
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? 0
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
        switch kind {
        case .stack:
            align = .center
            stackAlign = try c.decodeIfPresent(StackAlign.self, forKey: .align) ?? .center
        case .column, .row:
            gap = try c.decodeIfPresent(Int.self, forKey: .gap) ?? 0
            align = try c.decodeIfPresent(Align.self, forKey: .align) ?? (kind == .row ? .center : .start)
            arrange = try c.decodeIfPresent(Align.self, forKey: .arrange) ?? .start
        }
    }
}

public struct SpacerNode: Decodable, Sendable {
    public var size: Int?
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, size, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        size = try c.decodeIfPresent(Int.self, forKey: .size)
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct TextNode: Decodable, Sendable {
    public var value: String
    public var style: TextStyleToken = .body
    public var color = "fg"
    public var align: Align = .start
    public var maxLines = 2
    public var font: FontToken?
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, value, style, color, align, maxLines, font, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(String.self, forKey: .value)
        style = try c.decodeIfPresent(TextStyleToken.self, forKey: .style) ?? .body
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "fg"
        align = try c.decodeIfPresent(Align.self, forKey: .align) ?? .start
        maxLines = try c.decodeIfPresent(Int.self, forKey: .maxLines) ?? 2
        font = try c.decodeIfPresent(FontToken.self, forKey: .font)
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct IconNode: Decodable, Sendable {
    public var name: String
    public var size = 24
    public var color = "fg"
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, name, size, color, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        name = try c.decode(String.self, forKey: .name)
        size = try c.decodeIfPresent(Int.self, forKey: .size) ?? 24
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "fg"
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct ProgressNode: Decodable, Sendable {
    public var value: String
    public var kind: ProgressKind = .bar
    public var color = "accent"
    public var track = "muted"
    public var size = 48
    public var thickness = 6
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, value, kind, color, track, size, thickness, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(String.self, forKey: .value)
        kind = try c.decodeIfPresent(ProgressKind.self, forKey: .kind) ?? .bar
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        track = try c.decodeIfPresent(String.self, forKey: .track) ?? "muted"
        size = try c.decodeIfPresent(Int.self, forKey: .size) ?? 48
        thickness = try c.decodeIfPresent(Int.self, forKey: .thickness) ?? 6
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct ShapeNode: Decodable, Sendable {
    public var shape: ShapeKind = .dot
    public var size = 8
    public var width: Int?
    public var height: Int?
    public var color = "accent"
    public var radius = 0
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, shape, size, width, height, color, radius, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        shape = try c.decodeIfPresent(ShapeKind.self, forKey: .shape) ?? .dot
        size = try c.decodeIfPresent(Int.self, forKey: .size) ?? 8
        width = try c.decodeIfPresent(Int.self, forKey: .width)
        height = try c.decodeIfPresent(Int.self, forKey: .height)
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? 0
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

/// Bundled icon set; every platform ships these names.
public enum Icons {
    public static let names: Set<String> = [
        "sun", "moon", "cloud", "rain", "snow", "bolt", "drop",
        "battery", "heart", "star", "sparkle", "check", "clock", "calendar", "pin", "music",
    ]
    /// SF Symbols used for each bundled icon (same table as IconPaths.sfSymbols in Kotlin).
    public static let sfSymbols: [String: String] = [
        "sun": "sun.max.fill", "moon": "moon.fill", "cloud": "cloud.fill", "rain": "cloud.rain.fill",
        "snow": "snowflake", "bolt": "bolt.fill", "drop": "drop.fill", "battery": "battery.75percent",
        "heart": "heart.fill", "star": "star.fill", "sparkle": "sparkle", "check": "checkmark",
        "clock": "clock", "calendar": "calendar", "pin": "mappin", "music": "music.note",
    ]
}

// MARK: Strict decoding helpers

struct AnyKey: CodingKey {
    var stringValue: String
    var intValue: Int? { nil }
    init(_ s: String) { stringValue = s }
    init?(stringValue: String) { self.stringValue = stringValue }
    init?(intValue: Int) { nil }
}

func checkKeys<K: CodingKey & CaseIterable>(_ decoder: Decoder, _ keys: K.Type) throws {
    let allowed = Set(K.allCases.map(\.stringValue))
    let c = try decoder.container(keyedBy: AnyKey.self)
    for key in c.allKeys where !allowed.contains(key.stringValue) {
        throw DecodingError.dataCorrupted(.init(codingPath: c.codingPath + [key], debugDescription: "Unknown key \"\(key.stringValue)\""))
    }
}
