import Foundation

/// Repairs small, unambiguous problems (out-of-range numbers, over-long text, too many children)
/// so a nearly-right AI answer does not cost a retry. Anything it cannot fix safely is left for
/// the validator to report. Same rules and messages as AutoFix.kt and autofix.rs.
///
/// The Kotlin and Rust versions work on the parsed model and encode it again. DotSpec is
/// Decodable only on Swift, so this one works on the JSON itself: it changes only the values
/// it fixes and leaves everything else, unknown keys and broken parts included, for the
/// parser and validator. When nothing needs fixing, the bytes come back unchanged.
public enum DotSpecAutoFix {
    public struct Result: Sendable {
        /// The repaired JSON, or the input as it was when there was nothing to fix.
        public let json: Data
        /// One line per fix, like "$.root.padding clamped 40 -> 32".
        public let fixes: [String]
    }

    public static func fix(json: Data) -> Result {
        guard var root = (try? JSONSerialization.jsonObject(with: json)) as? [String: Any] else {
            return Result(json: json, fixes: [])
        }
        var fixer = Fixer()
        if let theme = root["theme"] as? [String: Any] {
            var t = theme
            fixer.clamp(&t, "radius", "$.theme.radius", 0...Limits.radiusMax)
            root["theme"] = t
        }
        if let node = root["root"] as? [String: Any] {
            root["root"] = fixer.node(node, "$.root")
        }
        // An unknown version becomes the lowest one that covers the spec; a v1 spec that uses
        // v2 features is moved up to v2. Needs the fixed JSON to parse; if it doesn't, the
        // parser reports it and the version is left alone unless it is unknown.
        let given = Fixer.int(root["v"]) ?? Limits.v1
        var needed: Int?
        if let body = try? JSONSerialization.data(withJSONObject: root), let spec = try? DotSpec.parse(body) {
            needed = Versions.required(spec)
        }
        let unknown = given < Limits.v1 || given > Limits.version
        var v = given
        if let needed, unknown || given < needed { v = needed } else if needed == nil, unknown { v = Limits.version }
        if v != given {
            root["v"] = v
            fixer.fixes.append("$.v set to \(v)")
        }
        guard !fixer.fixes.isEmpty,
              let out = try? JSONSerialization.data(withJSONObject: root, options: [.sortedKeys, .withoutEscapingSlashes])
        else { return Result(json: json, fixes: []) }
        return Result(json: out, fixes: fixer.fixes)
    }

    private struct Fixer {
        var fixes: [String] = []

        /// A whole JSON number (not a bool, not a fraction), or nil.
        static func int(_ value: Any?) -> Int? {
            guard let n = value as? NSNumber, String(cString: n.objCType) != "c" else { return nil }
            let d = n.doubleValue
            guard d.isFinite, d.rounded() == d, abs(d) < 1e15 else { return nil }
            return Int(d)
        }

        mutating func clamp(_ obj: inout [String: Any], _ key: String, _ path: String, _ range: ClosedRange<Int>) {
            guard let v = Self.int(obj[key]) else { return }
            let c = min(max(v, range.lowerBound), range.upperBound)
            if c != v {
                obj[key] = c
                fixes.append("\(path) clamped \(v) -> \(c)")
            }
        }

        mutating func box(_ n: inout [String: Any], _ p: String) {
            for side in ["padTop", "padBottom", "padStart", "padEnd"] { clamp(&n, side, "\(p).\(side)", 0...Limits.paddingMax) }
            if var g = n["gradient"] as? [String: Any], let a = Self.int(g["angle"]) {
                let w = ((a % 360) + 360) % 360
                if w != a {
                    g["angle"] = w
                    n["gradient"] = g
                    fixes.append("\(p).gradient.angle wrapped \(a) -> \(w)")
                }
            }
            clamp(&n, "borderWidth", "\(p).borderWidth", Limits.border)
            clamp(&n, "width", "\(p).width", Limits.box)
            clamp(&n, "height", "\(p).height", Limits.box)
        }

        static func numbers(_ value: Any?) -> [Double]? {
            guard let list = value as? [Any] else { return nil }
            var out: [Double] = []
            for item in list {
                guard let n = item as? NSNumber, String(cString: n.objCType) != "c" else { return nil }
                out.append(n.doubleValue)
            }
            return out
        }

        mutating func node(_ input: [String: Any], _ p: String) -> [String: Any] {
            var n = input
            let type = n["type"] as? String
            if ["column", "row", "stack"].contains(type ?? ""), var children = n["children"] as? [Any] {
                if children.count > Limits.maxChildren {
                    fixes.append("\(p).children dropped \(children.count - Limits.maxChildren) extra children")
                    children = Array(children.prefix(Limits.maxChildren))
                }
                n["children"] = children.enumerated().map { i, child -> Any in
                    guard let c = child as? [String: Any] else { return child }
                    return node(c, "\(p).children[\(i)]")
                }
            }
            switch type {
            case "column", "row":
                clamp(&n, "padding", "\(p).padding", 0...Limits.paddingMax)
                clamp(&n, "gap", "\(p).gap", 0...Limits.gapMax)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
                box(&n, p)
            case "stack":
                clamp(&n, "padding", "\(p).padding", 0...Limits.paddingMax)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
                box(&n, p)
            case "spacer":
                clamp(&n, "size", "\(p).size", 0...Limits.spacerMax)
            case "text":
                if let value = n["value"] as? String, value.utf16.count > Limits.textMaxLen {
                    n["value"] = Self.truncate(value, Limits.textMaxLen)
                    fixes.append("\(p).value truncated to \(Limits.textMaxLen) characters")
                }
                clamp(&n, "maxLines", "\(p).maxLines", Limits.maxLines)
                clamp(&n, "size", "\(p).size", Limits.textSize)
            case "icon":
                clamp(&n, "size", "\(p).size", Limits.icon)
            case "progress":
                if let value = n["value"] as? String,
                   let literal = Double(value.trimmingCharacters(in: .whitespaces)),
                   literal.isFinite, !(0...1).contains(literal) {
                    let c = min(max(literal, 0), 1)
                    n["value"] = String(format: "%.1f", c)
                    fixes.append("\(p).value clamped \(literal) -> \(c)")
                }
                clamp(&n, "size", "\(p).size", Limits.ring)
                clamp(&n, "thickness", "\(p).thickness", Limits.thickness)
                clamp(&n, "segments", "\(p).segments", 0...Limits.segmentsMax)
            case "shape":
                clamp(&n, "size", "\(p).size", Limits.shapeSize)
                clamp(&n, "width", "\(p).width", Limits.rect)
                clamp(&n, "height", "\(p).height", Limits.rect)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
            case "chart":
                if var values = Self.numbers(n["values"]) {
                    let maxCount = Limits.chartValues.upperBound
                    if values.count > maxCount {
                        fixes.append("\(p).values dropped \(values.count - maxCount) extra values")
                        values = Array(values.prefix(maxCount))
                        n["values"] = values
                    }
                    if values.contains(where: { $0.isFinite && $0 < 0 }) {
                        fixes.append("\(p).values negative values set to 0")
                        values = values.map { $0.isFinite && $0 < 0 ? 0 : $0 }
                        n["values"] = values
                    }
                    if let h = Self.int(n["highlight"]), h < 0 || h >= values.count {
                        n.removeValue(forKey: "highlight")
                        fixes.append("\(p).highlight removed (no such value)")
                    }
                }
                clamp(&n, "height", "\(p).height", Limits.chartSize)
                clamp(&n, "width", "\(p).width", Limits.chartSize.lowerBound...Limits.box.upperBound)
                clamp(&n, "gap", "\(p).gap", 0...Limits.chartGapMax)
                clamp(&n, "radius", "\(p).radius", 0...Limits.chartRadiusMax)
                clamp(&n, "thickness", "\(p).thickness", Limits.line)
            case "grid":
                clamp(&n, "rows", "\(p).rows", 1...Limits.gridRowsMax)
                clamp(&n, "cols", "\(p).cols", 1...Limits.gridColsMax)
                if let rows = Self.int(n["rows"]), let cols = Self.int(n["cols"]), var values = Self.numbers(n["values"]) {
                    let cells = rows * cols
                    if values.count > cells {
                        fixes.append("\(p).values dropped \(values.count - cells) extra values")
                        values = Array(values.prefix(cells))
                        n["values"] = values
                    }
                    if values.contains(where: { $0.isFinite && ($0 < 0 || $0 > 1) }) {
                        fixes.append("\(p).values clamped to 0..1")
                        n["values"] = values.map { $0.isFinite ? min(max($0, 0), 1) : $0 }
                    }
                }
                clamp(&n, "cell", "\(p).cell", Limits.cell)
                clamp(&n, "gap", "\(p).gap", 0...Limits.cellGapMax)
            case "dotmatrix":
                if let value = n["value"] as? String, value.utf16.count > Limits.dotMatrixMaxLen {
                    n["value"] = Self.truncate(value, Limits.dotMatrixMaxLen)
                    fixes.append("\(p).value truncated to \(Limits.dotMatrixMaxLen) characters")
                }
                clamp(&n, "dot", "\(p).dot", Limits.dot)
                clamp(&n, "gap", "\(p).gap", 0...Limits.dotGapMax)
            case "clock":
                clamp(&n, "size", "\(p).size", Limits.clock)
            case "game":
                clamp(&n, "cols", "\(p).cols", Limits.gameCols)
                clamp(&n, "rows", "\(p).rows", Limits.gameRows)
                clamp(&n, "cell", "\(p).cell", Limits.cell)
                clamp(&n, "gap", "\(p).gap", 0...Limits.cellGapMax)
                clamp(&n, "speed", "\(p).speed", Limits.gameSpeed)
            case "html":
                clamp(&n, "height", "\(p).height", Limits.box)
                if let label = n["label"] as? String, label.utf16.count > Limits.labelMaxLen {
                    n["label"] = Self.truncate(label, Limits.labelMaxLen)
                    fixes.append("\(p).label truncated to \(Limits.labelMaxLen) characters")
                }
            case "image":
                clamp(&n, "width", "\(p).width", Limits.box)
                clamp(&n, "height", "\(p).height", Limits.box)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
                clamp(&n, "blur", "\(p).blur", 0...Limits.blurMax)
            default:
                break
            }
            return n
        }

        /// The longest prefix of whole characters (Unicode scalars) within `max` UTF-16 units,
        /// matching the validator's count and never splitting a surrogate pair.
        static func truncate(_ s: String, _ max: Int) -> String {
            var units = 0
            var out = String.UnicodeScalarView()
            for scalar in s.unicodeScalars {
                let w = scalar.utf16.count
                if units + w > max { break }
                units += w
                out.append(scalar)
            }
            return String(out)
        }
    }
}
