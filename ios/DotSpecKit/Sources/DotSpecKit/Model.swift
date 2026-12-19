import Foundation

// Swift port of kotlin/dotspec-core DotSpec.kt. Decoding is strict, like the Kotlin and Rust
// parsers: unknown keys, unknown node types and missing required fields are errors.
// The same samples/ and conformance/invalid.json files test all three.

public enum Limits {
    /// The newest version this package reads. v1 specs stay valid.
    public static let version = 3
    public static let v1 = 1
    public static let v2 = 2
    public static let v3 = 3
    public static let maxDepth = 6
    public static let maxNodes = 30
    public static let maxNodesV2 = 40
    public static func maxNodes(_ v: Int) -> Int { v >= 2 ? maxNodesV2 : maxNodes }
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
    public static let gradientMaxColors = 3
    public static let border = 1...4
    public static let box = 1...360
    public static let textSize = 8...120
    public static let segmentsMax = 60
    public static let chartValues = 2...32
    public static let chartValueMax = 1_000_000.0
    public static let chartSize = 16...240
    public static let chartGapMax = 12
    public static let chartRadiusMax = 16
    public static let line = 1...8
    public static let gridRowsMax = 16
    public static let gridColsMax = 32
    public static let gridMaxCells = 400
    public static let cell = 2...32
    public static let cellGapMax = 12
    public static let dotMatrixMaxLen = 48
    public static let dot = 1...12
    public static let dotGapMax = 6
    public static let clock = 32...240
    public static let blurMax = 24
    public static let gameCols = 6...24
    public static let gameRows = 5...16
    public static let gameSpeed = 1...10
    public static let maxGames = 1
    // v3
    public static let htmlMax = 16_000
    public static let cssMax = 8_000
    public static let jsMax = 16_000
    public static let maxHtml = 1
    public static let gameMaxThings = 8
    public static let gameMaxSpawns = 8
    public static let gameMaxHits = 16
    public static let gameActionsMax = 6
    public static let gameEveryMax = 10
    public static let gameJumpMax = 4
    public static let gameTailMax = 32
    public static let gameBodyMax = 8
    public static let gameBodyReach = 2
    public static let gameFireMax = 8
    public static let gameSpawnStartMax = 64
    public static let gameSpawnEveryMax = 100
    public static let gameKeepMax = 16
    public static let gameSpawnCellsMax = 64
    public static let gamePointsMax = 100
    public static let gameLivesMax = 9
    public static let gameGoalMax = 999
    public static let gameMaxEntities = 120
    public static let gameMaxWhen = 8
    public static let gameWhenAtMax = 9999
    public static let gameOpacityMin = 0.1
    public static let gameEdges = ["top", "bottom", "left", "right"]
    public static let sheetTitleMax = 40
    public static let sheetLabelMax = 40
    public static let sheetMaxRows = 6
    public static let androidPackage = "^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$"
    public static let iosScheme = "^[a-zA-Z][a-zA-Z0-9+.-]{0,31}$"
    /// Height of a game's score and button row.
    public static let gameControlsHeight = 28
}

public struct DotSpec: Decodable, Sendable {
    public var v: Int
    public var size: WidgetSize
    public var theme: Theme
    /// Data sources. Order is not guaranteed (JSONDecoder does not keep key order).
    public var data: [(key: String, source: DataSource)]
    public var root: Node
    /// v3: what a tap on the widget does, where no tapped container says otherwise.
    public var tap: TapAction?

    enum CodingKeys: String, CodingKey, CaseIterable { case v, size, theme, data, root, tap }

    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        v = try c.decodeIfPresent(Int.self, forKey: .v) ?? Limits.v1
        size = try c.decode(WidgetSize.self, forKey: .size)
        theme = try c.decodeIfPresent(Theme.self, forKey: .theme) ?? Theme()
        if c.contains(.data), try !c.decodeNil(forKey: .data) {
            let dc = try c.nestedContainer(keyedBy: AnyKey.self, forKey: .data)
            data = try dc.allKeys.map { ($0.stringValue, try dc.decode(DataSource.self, forKey: $0)) }
        } else {
            data = []
        }
        root = try c.decode(Node.self, forKey: .root)
        tap = try c.decodeIfPresent(TapAction.self, forKey: .tap)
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
    /// v2: round the widget's corners fully (a circle on a square widget).
    public var pill = false

    public init() {}
    enum CodingKeys: String, CodingKey, CaseIterable { case bg, fg, accent, muted, font, radius, pill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        bg = try c.decodeIfPresent(String.self, forKey: .bg) ?? bg
        fg = try c.decodeIfPresent(String.self, forKey: .fg) ?? fg
        accent = try c.decodeIfPresent(String.self, forKey: .accent) ?? accent
        muted = try c.decodeIfPresent(String.self, forKey: .muted) ?? muted
        font = try c.decodeIfPresent(FontToken.self, forKey: .font) ?? font
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? radius
        pill = try c.decodeIfPresent(Bool.self, forKey: .pill) ?? false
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

public enum ProgressKind: String, Decodable, Sendable { case bar, ring, arc }

/// v2 font weights.
public enum FontWeightToken: String, Decodable, Sendable {
    case thin, light, regular, medium, semibold, bold, black
    public var value: Int {
        switch self { case .thin: 100; case .light: 300; case .regular: 400; case .medium: 500; case .semibold: 600; case .bold: 700; case .black: 900 }
    }
}
public enum ChartKind: String, Decodable, Sendable { case bar, line, area }
public enum CellShape: String, Decodable, Sendable { case dot, square }
public enum TickKind: String, Decodable, Sendable { case none, hours, minutes }
public enum ImageFit: String, Decodable, Sendable { case cover, contain }
public enum GameKind: String, Codable, Sendable { case snake, shooter }

/// v2 linear gradient. angle uses CSS rules: 0 runs bottom to top, 90 left to right, 180 top to bottom.
public struct Gradient: Decodable, Sendable {
    public var colors: [String]
    public var angle = 180
    enum CodingKeys: String, CodingKey, CaseIterable { case colors, angle }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        colors = try c.decode([String].self, forKey: .colors)
        angle = try c.decodeIfPresent(Int.self, forKey: .angle) ?? 180
    }
}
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
    case chart(ChartNode)
    case grid(GridNode)
    case dotmatrix(DotMatrixNode)
    case clock(ClockNode)
    case game(GameNode)
    case image(ImageNode)
    case html(HtmlNode)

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
        case "chart": self = .chart(try ChartNode(from: decoder))
        case "grid": self = .grid(try GridNode(from: decoder))
        case "dotmatrix": self = .dotmatrix(try DotMatrixNode(from: decoder))
        case "clock": self = .clock(try ClockNode(from: decoder))
        case "game": self = .game(try GameNode(from: decoder))
        case "image": self = .image(try ImageNode(from: decoder))
        case "html": self = .html(try HtmlNode(from: decoder))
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
        case .chart(let n): n.grow
        case .grid(let n): n.grow
        case .dotmatrix(let n): n.grow
        case .clock(let n): n.grow
        case .game(let n): n.grow
        case .image(let n): n.grow
        case .html(let n): n.grow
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
        case .chart(let n): n.fill
        case .grid(let n): n.fill
        case .dotmatrix(let n): n.fill
        case .clock(let n): n.fill
        case .game(let n): n.fill
        case .image(let n): n.fill
        case .html(let n): n.fill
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
    // v2
    public var padTop: Int?
    public var padBottom: Int?
    public var padStart: Int?
    public var padEnd: Int?
    public var gradient: Gradient?
    public var border: String?
    public var borderWidth = 1
    public var pill = false
    public var width: Int?
    public var height: Int?
    /// v3: what a tap on this container does.
    public var tap: TapAction?

    /// Per-side padding: a side's own value, else padding.
    public var insets: (top: Int, end: Int, bottom: Int, start: Int) {
        (padTop ?? padding, padEnd ?? padding, padBottom ?? padding, padStart ?? padding)
    }

    enum CodingKeys: String, CodingKey, CaseIterable {
        case type, children, padding, gap, align, arrange, bg, radius, grow, fill
        case padTop, padBottom, padStart, padEnd, gradient, border, borderWidth, pill, width, height, tap
    }
    enum StackKeys: String, CodingKey, CaseIterable {
        case type, children, padding, align, bg, radius, grow, fill
        case padTop, padBottom, padStart, padEnd, gradient, border, borderWidth, pill, width, height, tap
    }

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
        padTop = try c.decodeIfPresent(Int.self, forKey: .padTop)
        padBottom = try c.decodeIfPresent(Int.self, forKey: .padBottom)
        padStart = try c.decodeIfPresent(Int.self, forKey: .padStart)
        padEnd = try c.decodeIfPresent(Int.self, forKey: .padEnd)
        gradient = try c.decodeIfPresent(Gradient.self, forKey: .gradient)
        border = try c.decodeIfPresent(String.self, forKey: .border)
        borderWidth = try c.decodeIfPresent(Int.self, forKey: .borderWidth) ?? 1
        pill = try c.decodeIfPresent(Bool.self, forKey: .pill) ?? false
        width = try c.decodeIfPresent(Int.self, forKey: .width)
        height = try c.decodeIfPresent(Int.self, forKey: .height)
        tap = try c.decodeIfPresent(TapAction.self, forKey: .tap)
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
    public var weight: FontWeightToken?
    public var size: Int?
    public var strike = false
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, value, style, color, align, maxLines, font, weight, size, strike, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(String.self, forKey: .value)
        style = try c.decodeIfPresent(TextStyleToken.self, forKey: .style) ?? .body
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "fg"
        align = try c.decodeIfPresent(Align.self, forKey: .align) ?? .start
        maxLines = try c.decodeIfPresent(Int.self, forKey: .maxLines) ?? 2
        font = try c.decodeIfPresent(FontToken.self, forKey: .font)
        weight = try c.decodeIfPresent(FontWeightToken.self, forKey: .weight)
        size = try c.decodeIfPresent(Int.self, forKey: .size)
        strike = try c.decodeIfPresent(Bool.self, forKey: .strike) ?? false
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
    /// v2: split the bar or ring into this many segments (0 = solid).
    public var segments = 0
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, value, kind, color, track, size, thickness, segments, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(String.self, forKey: .value)
        kind = try c.decodeIfPresent(ProgressKind.self, forKey: .kind) ?? .bar
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        track = try c.decodeIfPresent(String.self, forKey: .track) ?? "muted"
        size = try c.decodeIfPresent(Int.self, forKey: .size) ?? 48
        thickness = try c.decodeIfPresent(Int.self, forKey: .thickness) ?? 6
        segments = try c.decodeIfPresent(Int.self, forKey: .segments) ?? 0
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

// MARK: v2 nodes

public struct ChartNode: Decodable, Sendable {
    public var kind: ChartKind = .bar
    public var values: [Double]
    public var max: Double?
    public var color = "accent"
    public var dim = "muted"
    public var track: String?
    public var highlight: Int?
    public var height = 64
    public var width: Int?
    public var gap = 3
    public var radius = 2
    public var thickness = 2
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, kind, values, max, color, dim, track, highlight, height, width, gap, radius, thickness, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = try c.decodeIfPresent(ChartKind.self, forKey: .kind) ?? .bar
        values = try c.decode([Double].self, forKey: .values)
        max = try c.decodeIfPresent(Double.self, forKey: .max)
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        dim = try c.decodeIfPresent(String.self, forKey: .dim) ?? "muted"
        track = try c.decodeIfPresent(String.self, forKey: .track)
        highlight = try c.decodeIfPresent(Int.self, forKey: .highlight)
        height = try c.decodeIfPresent(Int.self, forKey: .height) ?? 64
        width = try c.decodeIfPresent(Int.self, forKey: .width)
        gap = try c.decodeIfPresent(Int.self, forKey: .gap) ?? 3
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? 2
        thickness = try c.decodeIfPresent(Int.self, forKey: .thickness) ?? 2
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct GridNode: Decodable, Sendable {
    public var rows: Int
    public var cols: Int
    public var values: [Double]?
    public var progress: String?
    public var cell = 6
    public var gap = 3
    public var shape: CellShape = .dot
    public var color = "accent"
    public var track = "muted"
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, rows, cols, values, progress, cell, gap, shape, color, track, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        rows = try c.decode(Int.self, forKey: .rows)
        cols = try c.decode(Int.self, forKey: .cols)
        values = try c.decodeIfPresent([Double].self, forKey: .values)
        progress = try c.decodeIfPresent(String.self, forKey: .progress)
        cell = try c.decodeIfPresent(Int.self, forKey: .cell) ?? 6
        gap = try c.decodeIfPresent(Int.self, forKey: .gap) ?? 3
        shape = try c.decodeIfPresent(CellShape.self, forKey: .shape) ?? .dot
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        track = try c.decodeIfPresent(String.self, forKey: .track) ?? "muted"
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct DotMatrixNode: Decodable, Sendable {
    public var value: String
    public var dot = 3
    public var gap = 1
    public var shape: CellShape = .dot
    public var color = "fg"
    public var off: String?
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, value, dot, gap, shape, color, off, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        value = try c.decode(String.self, forKey: .value)
        dot = try c.decodeIfPresent(Int.self, forKey: .dot) ?? 3
        gap = try c.decodeIfPresent(Int.self, forKey: .gap) ?? 1
        shape = try c.decodeIfPresent(CellShape.self, forKey: .shape) ?? .dot
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "fg"
        off = try c.decodeIfPresent(String.self, forKey: .off)
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct ClockNode: Decodable, Sendable {
    public var size = 96
    public var face: String?
    public var hands = "fg"
    public var accent = "accent"
    public var ticks: TickKind = .hours
    public var tickColor = "muted"
    public var zone: String?
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, size, face, hands, accent, ticks, tickColor, zone, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        size = try c.decodeIfPresent(Int.self, forKey: .size) ?? 96
        face = try c.decodeIfPresent(String.self, forKey: .face)
        hands = try c.decodeIfPresent(String.self, forKey: .hands) ?? "fg"
        accent = try c.decodeIfPresent(String.self, forKey: .accent) ?? "accent"
        ticks = try c.decodeIfPresent(TickKind.self, forKey: .ticks) ?? .hours
        tickColor = try c.decodeIfPresent(String.self, forKey: .tickColor) ?? "muted"
        zone = try c.decodeIfPresent(String.self, forKey: .zone)
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

/// v2: a small game on a dot board: a built-in kind (snake or shooter), or in v3 a whole game
/// described by rules. See Games.swift and GameEngine.swift.
public struct GameNode: Decodable, Sendable {
    public var kind: GameKind?
    public var rules: GameRules?
    public var cols = 12
    public var rows = 8
    public var cell = 6
    public var gap = 2
    public var shape: CellShape = .dot
    public var color = "accent"
    public var target = "fg"
    public var track = "muted"
    public var speed = 5
    public var controls = true
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, kind, rules, cols, rows, cell, gap, shape, color, target, track, speed, controls, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = try c.decodeIfPresent(GameKind.self, forKey: .kind)
        rules = try c.decodeIfPresent(GameRules.self, forKey: .rules)
        cols = try c.decodeIfPresent(Int.self, forKey: .cols) ?? 12
        rows = try c.decodeIfPresent(Int.self, forKey: .rows) ?? 8
        cell = try c.decodeIfPresent(Int.self, forKey: .cell) ?? 6
        gap = try c.decodeIfPresent(Int.self, forKey: .gap) ?? 2
        shape = try c.decodeIfPresent(CellShape.self, forKey: .shape) ?? .dot
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? "accent"
        target = try c.decodeIfPresent(String.self, forKey: .target) ?? "fg"
        track = try c.decodeIfPresent(String.self, forKey: .track) ?? "muted"
        speed = try c.decodeIfPresent(Int.self, forKey: .speed) ?? 5
        controls = try c.decodeIfPresent(Bool.self, forKey: .controls) ?? true
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

public struct ImageNode: Decodable, Sendable {
    public var src: String
    public var width: Int?
    public var height: Int?
    public var fit: ImageFit = .cover
    public var radius = 0
    public var pill = false
    public var scrim: String?
    public var blur = 0
    public var grow = false
    public var fill = false
    enum CodingKeys: String, CodingKey, CaseIterable { case type, src, width, height, fit, radius, pill, scrim, blur, grow, fill }
    public init(from decoder: Decoder) throws {
        try checkKeys(decoder, CodingKeys.self)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        src = try c.decode(String.self, forKey: .src)
        width = try c.decodeIfPresent(Int.self, forKey: .width)
        height = try c.decodeIfPresent(Int.self, forKey: .height)
        fit = try c.decodeIfPresent(ImageFit.self, forKey: .fit) ?? .cover
        radius = try c.decodeIfPresent(Int.self, forKey: .radius) ?? 0
        pill = try c.decodeIfPresent(Bool.self, forKey: .pill) ?? false
        scrim = try c.decodeIfPresent(String.self, forKey: .scrim)
        blur = try c.decodeIfPresent(Int.self, forKey: .blur) ?? 0
        grow = try c.decodeIfPresent(Bool.self, forKey: .grow) ?? false
        fill = try c.decodeIfPresent(Bool.self, forKey: .fill) ?? false
    }
}

/// Bundled icon set; every platform ships these names.
public enum Icons {
    public static let v1: Set<String> = [
        "sun", "moon", "cloud", "rain", "snow", "bolt", "drop",
        "battery", "heart", "star", "sparkle", "check", "clock", "calendar", "pin", "music",
    ]
    /// Icons added in DotSpec v2.
    public static let v2: Set<String> = [
        "play", "pause", "plus", "arrow_up", "arrow_down", "arrow_right", "circle", "check_circle",
        "flame", "mail", "wifi", "bell", "home", "lock", "person", "bed",
    ]
    public static let names: Set<String> = v1.union(v2)
    /// SF Symbols used for each bundled icon (same table as IconPaths.sfSymbols in Kotlin).
    public static let sfSymbols: [String: String] = [
        "sun": "sun.max.fill", "moon": "moon.fill", "cloud": "cloud.fill", "rain": "cloud.rain.fill",
        "snow": "snowflake", "bolt": "bolt.fill", "drop": "drop.fill", "battery": "battery.75percent",
        "heart": "heart.fill", "star": "star.fill", "sparkle": "sparkle", "check": "checkmark",
        "clock": "clock", "calendar": "calendar", "pin": "mappin", "music": "music.note",
        "play": "play.fill", "pause": "pause.fill", "plus": "plus", "arrow_up": "arrow.up",
        "arrow_down": "arrow.down", "arrow_right": "arrow.right", "circle": "circle",
        "check_circle": "checkmark.circle", "flame": "flame.fill", "mail": "envelope", "wifi": "wifi",
        "bell": "bell.fill", "home": "house.fill", "lock": "lock.fill", "person": "person.fill",
        "bed": "bed.double.fill",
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
