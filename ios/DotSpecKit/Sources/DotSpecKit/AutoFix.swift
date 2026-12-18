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
        if let v = Fixer.int(root["v"]), v != Limits.version {
            root["v"] = Limits.version
            fixer.fixes.append("$.v set to \(Limits.version)")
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
            case "stack":
                clamp(&n, "padding", "\(p).padding", 0...Limits.paddingMax)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
            case "spacer":
                clamp(&n, "size", "\(p).size", 0...Limits.spacerMax)
            case "text":
                if let value = n["value"] as? String, value.utf16.count > Limits.textMaxLen {
                    n["value"] = Self.truncate(value, Limits.textMaxLen)
                    fixes.append("\(p).value truncated to \(Limits.textMaxLen) characters")
                }
                clamp(&n, "maxLines", "\(p).maxLines", Limits.maxLines)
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
            case "shape":
                clamp(&n, "size", "\(p).size", Limits.shapeSize)
                clamp(&n, "width", "\(p).width", Limits.rect)
                clamp(&n, "height", "\(p).height", Limits.rect)
                clamp(&n, "radius", "\(p).radius", 0...Limits.radiusMax)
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
