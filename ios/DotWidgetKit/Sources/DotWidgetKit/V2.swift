import Foundation

// DotWidget v2 support shared by the validator, auto-fix and renderer: version detection,
// the dot-matrix font and drawing maths. Copies of Versions.kt, DotMatrixFont.kt and
// Geometry.kt; the conformance tests keep them in step.

public enum Versions {
    public struct Feature: Sendable, Equatable {
        public let path: String
        public let what: String
    }

    /// Every v2 feature the spec uses, in tree order. Empty means v1 is enough.
    public static func v2Features(_ spec: DotWidgetSpec) -> [Feature] {
        var out: [Feature] = []
        func visit(_ node: Node, _ path: String) {
            func f(_ field: String, _ what: String? = nil) { out.append(Feature(path: "\(path).\(field)", what: what ?? field)) }
            switch node {
            case .chart: out.append(Feature(path: path, what: "chart nodes"))
            case .grid: out.append(Feature(path: path, what: "grid nodes"))
            case .dotmatrix: out.append(Feature(path: path, what: "dotmatrix nodes"))
            case .clock: out.append(Feature(path: path, what: "clock nodes"))
            case .image: out.append(Feature(path: path, what: "image nodes"))
            case .text(let t):
                if t.weight != nil { f("weight") }
                if t.size != nil { f("size") }
                if t.strike { f("strike") }
            case .icon(let i):
                if Templates.single(i.name) == nil, Icons.v2.contains(i.name) { f("name", "the icon \"\(i.name)\"") }
            case .progress(let p):
                if p.kind == .arc { f("kind", "arc progress") }
                if p.segments != 0 { f("segments") }
            default: break
            }
            if let c = node.container {
                if c.padTop != nil { f("padTop") }
                if c.padBottom != nil { f("padBottom") }
                if c.padStart != nil { f("padStart") }
                if c.padEnd != nil { f("padEnd") }
                if c.gradient != nil { f("gradient") }
                if c.border != nil { f("border") }
                if c.borderWidth != 1 { f("borderWidth") }
                if c.pill { f("pill") }
                if c.width != nil { f("width") }
                if c.height != nil { f("height") }
                for (i, child) in c.children.enumerated() { visit(child, "\(path).children[\(i)]") }
            }
        }
        visit(spec.root, "$.root")
        if spec.theme.pill { out.append(Feature(path: "$.theme.pill", what: "pill")) }
        return out
    }

    /// Every v3 feature the spec uses: grid palettes and tap actions. Empty means v2 is enough.
    public static func v3Features(_ spec: DotWidgetSpec) -> [Feature] {
        var out: [Feature] = []
        func visit(_ node: Node, _ path: String) {
            if case .grid(let g) = node, g.colors != nil { out.append(Feature(path: "\(path).colors", what: "grid palettes")) }
            if let c = node.container {
                if c.tap != nil { out.append(Feature(path: "\(path).tap", what: "tap actions")) }
                for (i, child) in c.children.enumerated() { visit(child, "\(path).children[\(i)]") }
            }
        }
        if spec.tap != nil { out.append(Feature(path: "$.tap", what: "tap actions")) }
        visit(spec.root, "$.root")
        return out
    }

    /// The lowest version that can describe this spec.
    public static func required(_ spec: DotWidgetSpec) -> Int {
        if !v3Features(spec).isEmpty { return 3 }
        if !v2Features(spec).isEmpty { return 2 }
        var count = 0
        spec.root.walk { _, _ in count += 1 }
        return count > Limits.maxNodes ? 2 : 1
    }
}

/// The 5x7 dot-matrix font behind dotmatrix nodes. Same table as DotMatrixFont.kt.
public enum DotMatrixFont {
    public static let rows = 7

    public static let glyphs: [Character: [String]] = [
        "0": [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
        "1": ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
        "2": [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
        "3": ["#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."],
        "4": ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
        "5": ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
        "6": ["..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."],
        "7": ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
        "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
        "9": [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."],
        "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
        "B": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
        "C": [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
        "D": ["###..", "#..#.", "#...#", "#...#", "#...#", "#..#.", "###.."],
        "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
        "F": ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
        "G": [".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"],
        "H": ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
        "I": [".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."],
        "J": ["..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."],
        "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
        "L": ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
        "M": ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"],
        "N": ["#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"],
        "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
        "P": ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
        "Q": [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
        "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
        "S": [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
        "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
        "U": ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
        "V": ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
        "W": ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."],
        "X": ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"],
        "Y": ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
        "Z": ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"],
        " ": ["...", "...", "...", "...", "...", "...", "..."],
        ":": [".", ".", "#", ".", "#", ".", "."],
        ".": [".", ".", ".", ".", ".", ".", "#"],
        ",": ["..", "..", "..", "..", "..", ".#", "#."],
        "'": ["#", "#", ".", ".", ".", ".", "."],
        "!": ["#", "#", "#", "#", "#", ".", "#"],
        "-": ["...", "...", "...", "###", "...", "...", "..."],
        "+": [".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."],
        "/": ["....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."],
        "%": ["##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"],
        "?": [".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."],
        "#": [".#.#.", ".#.#.", "#####", ".#.#.", "#####", ".#.#.", ".#.#."],
        "°": [".#.", "#.#", ".#.", "...", "...", "...", "..."],
    ]

    static func upper(_ c: Character) -> Character {
        let u = String(c).uppercased()
        return u.count == 1 ? Character(u) : c
    }

    /// True when the character has a glyph (lowercase letters draw as uppercase).
    public static func supports(_ c: Character) -> Bool { glyphs[upper(c)] != nil }

    /// lit[row][col] over the whole text, one blank column between glyphs.
    public static func layout(_ text: String) -> (cols: Int, lit: [[Bool]]) {
        let shapes = text.map { glyphs[upper($0)] ?? glyphs[" "]! }
        let cols = shapes.isEmpty ? 0 : shapes.reduce(0) { $0 + $1[0].count } + shapes.count - 1
        var lit = Array(repeating: Array(repeating: false, count: cols), count: rows)
        var x = 0
        for (i, glyph) in shapes.enumerated() {
            if i > 0 { x += 1 }
            let w = glyph[0].count
            for r in 0..<rows {
                for (c, ch) in glyph[r].enumerated() where ch == "#" { lit[r][x + c] = true }
            }
            x += w
        }
        return (cols, lit)
    }

    public static func size(cols: Int, dot: Int, gap: Int) -> (width: Int, height: Int) {
        (cols == 0 ? 0 : cols * dot + (cols - 1) * gap, rows * dot + (rows - 1) * gap)
    }
}

/// Drawing maths shared with Geometry.kt.
public enum Geometry {
    public static let arcStart = 135.0
    public static let arcSweep = 270.0

    public static func chartTop(_ values: [Double], _ max: Double?) -> Double {
        let top = (max.flatMap { $0 > 0 ? $0 : nil }) ?? values.max() ?? 1
        return top <= 0 ? 1 : top
    }

    public static func bars(_ values: [Double], _ max: Double?, width: Double, height: Double, gap: Double) -> [CGRect] {
        guard !values.isEmpty else { return [] }
        let top = chartTop(values, max)
        let n = Double(values.count)
        let bw = Swift.max((width - gap * (n - 1)) / n, 1)
        return values.enumerated().map { i, v in
            let h = height * Swift.min(Swift.max(v / top, 0), 1)
            return CGRect(x: Double(i) * (bw + gap), y: height - h, width: bw, height: h)
        }
    }

    public static func barSlots(_ count: Int, width: Double, height: Double, gap: Double) -> [CGRect] {
        guard count > 0 else { return [] }
        let n = Double(count)
        let bw = Swift.max((width - gap * (n - 1)) / n, 1)
        return (0..<count).map { CGRect(x: Double($0) * (bw + gap), y: 0, width: bw, height: height) }
    }

    public static func linePoints(_ values: [Double], _ max: Double?, width: Double, height: Double, inset: Double) -> [CGPoint] {
        guard !values.isEmpty else { return [] }
        let top = chartTop(values, max)
        let n = values.count
        let w = width - 2 * inset, h = height - 2 * inset
        return values.enumerated().map { i, v in
            let f = Swift.min(Swift.max(v / top, 0), 1)
            let x = inset + (n == 1 ? w / 2 : w * Double(i) / Double(n - 1))
            return CGPoint(x: x, y: inset + h * (1 - f))
        }
    }

    public static func segments(_ count: Int, gapFraction: Double) -> [(start: Double, length: Double)] {
        if count <= 1 { return [(0, 1)] }
        let each = (1 - gapFraction * Double(count - 1)) / Double(count)
        return (0..<count).map { (Double($0) * (each + gapFraction), Swift.max(each, 0.001)) }
    }

    public static func segmentGap(_ count: Int) -> Double { count <= 1 ? 0 : Swift.min(0.02, 0.3 / Double(count)) }

    public static func cellAlpha(_ level: Double) -> Double { 0.3 + 0.7 * Swift.min(Swift.max(level, 0), 1) }

    /// Level of each grid cell from 0 to 1, row by row.
    public static func gridLevels(_ node: GridNode, fraction: (String) -> Double) -> [Double] {
        let cells = Swift.max(node.rows * node.cols, 0)
        if let values = node.values {
            if node.colors != nil { return (0..<cells).map { i in i < values.count && values[i] > 0 ? 1 : 0 } }
            return (0..<cells).map { i in i < values.count ? Swift.min(Swift.max(values[i], 0), 1) : 0 }
        }
        guard let p = node.progress else { return Array(repeating: 0, count: cells) }
        let lit = Int((Swift.min(Swift.max(fraction(p), 0), 1) * Double(cells)).rounded())
        return (0..<cells).map { $0 < lit ? 1 : 0 }
    }

    /// For a grid with a palette (a board): each cell's colour, 0 for empty and k for colors[k - 1].
    public static func gridColors(_ node: GridNode) -> [Int]? {
        guard let palette = node.colors else { return nil }
        let values = node.values ?? []
        return (0..<Swift.max(node.rows * node.cols, 0)).map { i in
            let v = i < values.count ? Int(values[i].rounded()) : 0
            return v < 0 || v > palette.count ? 0 : v
        }
    }

    public static func litSegments(_ count: Int, _ fraction: Double) -> Int {
        Int((Swift.min(Swift.max(fraction, 0), 1) * Double(count)).rounded())
    }

    /// Hour and minute hand angles in degrees clockwise from 12.
    public static func handAngles(hour: Int, minute: Int) -> (hour: Double, minute: Double) {
        let m = Swift.min(Swift.max(minute, 0), 59)
        return (Double(hour % 12) * 30 + Double(m) * 0.5, Double(m) * 6)
    }

    public static func onCircle(cx: Double, cy: Double, r: Double, degreesFromTop: Double) -> CGPoint {
        let rad = (degreesFromTop - 90) * .pi / 180
        return CGPoint(x: cx + r * cos(rad), y: cy + r * sin(rad))
    }

    /// Unit start and end points of a CSS-angle gradient over a box (for SwiftUI UnitPoint).
    public static func gradientUnitLine(_ angle: Int) -> (start: CGPoint, end: CGPoint) {
        let rad = Double(angle) * .pi / 180
        let dx = sin(rad), dy = -cos(rad)
        return (CGPoint(x: 0.5 - dx / 2, y: 0.5 - dy / 2), CGPoint(x: 0.5 + dx / 2, y: 0.5 + dy / 2))
    }
}
