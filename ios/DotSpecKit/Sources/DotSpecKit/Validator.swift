import Foundation

// Swift copy of DotSpecValidator.kt: same rules, same issue codes.

public struct Issue: Sendable, CustomStringConvertible {
    public enum Severity: Sendable { case error, warning }
    public let path: String
    public let code: String
    public let message: String
    public let severity: Severity
    public var description: String { "\(severity) \(path) [\(code)] \(message)" }
}

public struct ValidationResult: Sendable {
    public let issues: [Issue]
    public var errors: [Issue] { issues.filter { $0.severity == .error } }
    public var isValid: Bool { errors.isEmpty }
}

public enum DotSpecValidator {
    private static let reserved = Set(Bindings.globals.keys)
    static let dataKey = try! NSRegularExpression(pattern: "^[a-z][a-z0-9_]{0,15}$")
    private static let urlLike = try! NSRegularExpression(
        pattern: #"(://|www\.|\b[a-z0-9-]+\.(com|net|org|in|io|app|xyz|me|co|ly|link|gg|tv)\b)"#,
        options: [.caseInsensitive]
    )
    private static let controlChars = try! NSRegularExpression(pattern: #"[\x{0}-\x{8}\x{B}\x{C}\x{E}-\x{1F}\x{7F}]"#)

    /// Parse then validate. A parse failure is one "parse" issue.
    public static func validate(json: Data) -> (DotSpec?, ValidationResult) {
        do {
            let spec = try DotSpec.parse(json)
            return (spec, validate(spec))
        } catch {
            return (nil, ValidationResult(issues: [Issue(path: "$", code: "parse", message: "\(error)", severity: .error)]))
        }
    }

    public static func validate(_ spec: DotSpec) -> ValidationResult {
        var issues: [Issue] = []
        func err(_ p: String, _ code: String, _ msg: String) { issues.append(Issue(path: p, code: code, message: msg, severity: .error)) }

        if spec.v < Limits.v1 || spec.v > Limits.version {
            err("$.v", "version", "Unknown DotSpec version \(spec.v); use 1, 2 or \(Limits.version).")
        } else {
            if spec.v < 2 {
                for f in Versions.v2Features(spec) {
                    err(f.path, "version", "This uses \(f.what), which needs DotSpec v2; set \"v\": 2.")
                }
            }
            if spec.v < 3 {
                for f in Versions.v3Features(spec) {
                    err(f.path, "version", "This uses \(f.what), which needs DotSpec v3; set \"v\": 3.")
                }
            }
        }

        let t = spec.theme
        for (k, v) in [("bg", t.bg), ("fg", t.fg), ("accent", t.accent), ("muted", t.muted)] where !Colors.isHex(v) {
            err("$.theme.\(k)", "color", "Theme colours must be hex like #1A1A1A or #1A1A1ACC.")
        }
        range(&issues, "$.theme.radius", t.radius, 0...Limits.radiusMax)
        if let bg = Colors.rgba(t.bg), let fg = Colors.rgba(t.fg) {
            let c = Colors.contrast(bg, fg)
            if c < Limits.minContrast {
                issues.append(Issue(path: "$.theme", code: "contrast",
                                    message: "fg on bg contrast is \((c * 10).rounded() / 10):1; aim for at least \(Limits.minContrast):1.",
                                    severity: .warning))
            }
        }

        if spec.data.count > Limits.maxDataSources { err("$.data", "data_count", "At most \(Limits.maxDataSources) data sources.") }
        for (key, src) in spec.data {
            let p = "$.data.\(key)"
            if !matches(dataKey, key) { err(p, "data_key", "Data keys are lowercase letters, digits and _, starting with a letter, up to 16 chars.") }
            if reserved.contains(key) { err(p, "data_key", "\"\(key)\" is a built-in namespace; pick another key.") }
            switch src {
            case .countdown(let c):
                let to = LocalDate.parse(c.to)
                if to == nil { err("\(p).to", "date", "Use a real date in YYYY-MM-DD form.") }
                if let fromStr = c.from {
                    if let from = LocalDate.parse(fromStr) {
                        if let to, from >= to { err("\(p).from", "date_order", "from must be before to.") }
                    } else {
                        err("\(p).from", "date", "Use a real date in YYYY-MM-DD form.")
                    }
                }
                if let l = c.label { text(&issues, "\(p).label", l, Limits.labelMaxLen) }
            case .clock(let c):
                if TimeZone(identifier: c.tz) == nil { err("\(p).tz", "timezone", "Unknown time zone \"\(c.tz)\". Use an IANA id like Asia/Dubai.") }
                if let l = c.label { text(&issues, "\(p).label", l, Limits.clockLabelMaxLen) }
            }
        }

        if let tap = spec.tap { checkTap(spec, tap, "$.tap", &issues) }

        var count = 0, maxDepth = 0
        func visit(_ node: Node, _ path: String, _ depth: Int) {
            count += 1
            maxDepth = max(maxDepth, depth)
            checkNode(spec, node, path, &issues)
            for (i, child) in (node.container?.children ?? []).enumerated() { visit(child, "\(path).children[\(i)]", depth + 1) }
        }
        visit(spec.root, "$.root", 1)
        let maxNodes = Limits.maxNodes(spec.v)
        if count > maxNodes {
            let more = spec.v < 2 && count <= Limits.maxNodesV2 ? " DotSpec v2 allows \(Limits.maxNodesV2)." : ""
            err("$.root", "node_count", "Too many nodes (\(count)); the limit is \(maxNodes).\(more)")
        }
        var games = 0
        spec.root.walk { node, _ in if case .game = node { games += 1 } }
        if games > Limits.maxGames { err("$.root", "games", "A widget can have only one game node (found \(games)).") }
        var pages = 0
        spec.root.walk { node, _ in if case .html = node { pages += 1 } }
        if pages > Limits.maxHtml { err("$.root", "html", "A widget can have only one html node (found \(pages)).") }
        if maxDepth > Limits.maxDepth { err("$.root", "depth", "Tree is \(maxDepth) levels deep; the limit is \(Limits.maxDepth).") }
        return ValidationResult(issues: issues)
    }

    private static func checkNode(_ spec: DotSpec, _ node: Node, _ path: String, _ issues: inout [Issue]) {
        func err(_ p: String, _ code: String, _ msg: String) { issues.append(Issue(path: p, code: code, message: msg, severity: .error)) }
        func color(_ p: String, _ v: String?) {
            if let v, !Colors.isRef(v) { err(p, "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.") }
        }

        if let c = node.container {
            if c.children.isEmpty { err("\(path).children", "empty", "A container needs at least one child.") }
            if c.children.count > Limits.maxChildren { err("\(path).children", "children", "At most \(Limits.maxChildren) children per container.") }
            range(&issues, "\(path).padding", c.padding, 0...Limits.paddingMax)
            range(&issues, "\(path).radius", c.radius, 0...Limits.radiusMax)
            color("\(path).bg", c.bg)
            if c.kind != .stack { range(&issues, "\(path).gap", c.gap, 0...Limits.gapMax) }
            for (name, v) in [("padTop", c.padTop), ("padBottom", c.padBottom), ("padStart", c.padStart), ("padEnd", c.padEnd)] {
                if let v { range(&issues, "\(path).\(name)", v, 0...Limits.paddingMax) }
            }
            if let g = c.gradient {
                if g.colors.count < 2 || g.colors.count > Limits.gradientMaxColors {
                    err("\(path).gradient.colors", "gradient", "A gradient needs 2 or \(Limits.gradientMaxColors) colours.")
                }
                for (i, col) in g.colors.enumerated() { color("\(path).gradient.colors[\(i)]", col) }
                range(&issues, "\(path).gradient.angle", g.angle, 0...359)
            }
            color("\(path).border", c.border)
            range(&issues, "\(path).borderWidth", c.borderWidth, Limits.border)
            if let w = c.width { range(&issues, "\(path).width", w, Limits.box) }
            if let h = c.height { range(&issues, "\(path).height", h, Limits.box) }
            if let tap = c.tap { checkTap(spec, tap, "\(path).tap", &issues) }
        }

        switch node {
        case .column, .row, .stack: break
        case .spacer(let s):
            if let size = s.size { range(&issues, "\(path).size", size, 0...Limits.spacerMax) }
        case .text(let t):
            text(&issues, "\(path).value", t.value, Limits.textMaxLen)
            range(&issues, "\(path).maxLines", t.maxLines, Limits.maxLines)
            color("\(path).color", t.color)
            if let size = t.size { range(&issues, "\(path).size", size, Limits.textSize) }
            template(spec, "\(path).value", t.value, &issues)
        case .icon(let i):
            range(&issues, "\(path).size", i.size, Limits.icon)
            color("\(path).color", i.color)
            if let b = Templates.single(i.name) {
                let def = Bindings.lookup(spec, b)
                if def == nil || def!.kind != .icon {
                    err("\(path).name", "binding", "\(b) is not an icon binding; use {{weather.icon}} or a bundled icon name.")
                }
            } else if !Icons.names.contains(i.name) {
                err("\(path).name", "icon", "Unknown icon \"\(i.name)\". Bundled icons: \(Icons.names.sorted().joined(separator: ", ")).")
            }
        case .progress(let p):
            range(&issues, "\(path).size", p.size, Limits.ring)
            range(&issues, "\(path).thickness", p.thickness, Limits.thickness)
            color("\(path).color", p.color)
            color("\(path).track", p.track)
            range(&issues, "\(path).segments", p.segments, 0...Limits.segmentsMax)
            fraction(spec, "\(path).value", p.value, &issues)
        case .shape(let s):
            range(&issues, "\(path).size", s.size, Limits.shapeSize)
            if let w = s.width { range(&issues, "\(path).width", w, Limits.rect) }
            if let h = s.height { range(&issues, "\(path).height", h, Limits.rect) }
            range(&issues, "\(path).radius", s.radius, 0...Limits.radiusMax)
            color("\(path).color", s.color)
        case .chart(let n):
            if !Limits.chartValues.contains(n.values.count) {
                err("\(path).values", "values", "A chart needs \(Limits.chartValues.lowerBound) to \(Limits.chartValues.upperBound) values.")
            }
            for (i, v) in n.values.enumerated() where !v.isFinite || v < 0 || v > Limits.chartValueMax {
                err("\(path).values[\(i)]", "range", "Chart values go from 0 to \(Int(Limits.chartValueMax)).")
            }
            if let m = n.max, !m.isFinite || m <= 0 || m > Limits.chartValueMax {
                err("\(path).max", "range", "max must be above 0 and at most \(Int(Limits.chartValueMax)).")
            }
            if let h = n.highlight, h < 0 || h >= n.values.count {
                err("\(path).highlight", "range", "highlight is an index into values: 0 to \(n.values.count - 1).")
            }
            range(&issues, "\(path).height", n.height, Limits.chartSize)
            if let w = n.width { range(&issues, "\(path).width", w, Limits.chartSize.lowerBound...Limits.box.upperBound) }
            range(&issues, "\(path).gap", n.gap, 0...Limits.chartGapMax)
            range(&issues, "\(path).radius", n.radius, 0...Limits.chartRadiusMax)
            range(&issues, "\(path).thickness", n.thickness, Limits.line)
            color("\(path).color", n.color)
            color("\(path).dim", n.dim)
            color("\(path).track", n.track)
        case .grid(let n):
            range(&issues, "\(path).rows", n.rows, 1...Limits.gridRowsMax)
            range(&issues, "\(path).cols", n.cols, 1...Limits.gridColsMax)
            let cells = n.rows.multipliedReportingOverflow(by: n.cols).partialValue
            if cells > Limits.gridMaxCells { err(path, "cells", "The grid has \(cells) cells; the limit is \(Limits.gridMaxCells).") }
            if n.values != nil, n.progress != nil { err(path, "grid", "Use values or progress, not both.") }
            if let vs = n.values {
                if vs.count > cells { err("\(path).values", "values", "values has \(vs.count) entries but the grid has \(cells) cells.") }
                for (i, v) in vs.enumerated() where !v.isFinite || v < 0 || v > 1 {
                    err("\(path).values[\(i)]", "range", "Grid values go from 0 to 1.")
                }
            }
            if let p = n.progress { fraction(spec, "\(path).progress", p, &issues) }
            range(&issues, "\(path).cell", n.cell, Limits.cell)
            range(&issues, "\(path).gap", n.gap, 0...Limits.cellGapMax)
            color("\(path).color", n.color)
            color("\(path).track", n.track)
        case .dotmatrix(let n):
            text(&issues, "\(path).value", n.value, Limits.dotMatrixMaxLen)
            template(spec, "\(path).value", n.value, &issues)
            if let segments = try? Templates.parse(n.value) {
                var bad: [Character] = []
                for case .literal(let t) in segments {
                    for c in t where !DotMatrixFont.supports(c) && !bad.contains(c) { bad.append(c) }
                }
                if !bad.isEmpty {
                    let list = bad.map { "\"\($0)\"" }.joined(separator: " ")
                    err("\(path).value", "glyph", "The dot-matrix font has no \(list). It has digits, A to Z, space and : . , - + / % ' ! ? # °.")
                }
            }
            range(&issues, "\(path).dot", n.dot, Limits.dot)
            range(&issues, "\(path).gap", n.gap, 0...Limits.dotGapMax)
            color("\(path).color", n.color)
            color("\(path).off", n.off)
        case .clock(let n):
            range(&issues, "\(path).size", n.size, Limits.clock)
            color("\(path).face", n.face)
            color("\(path).hands", n.hands)
            color("\(path).accent", n.accent)
            color("\(path).tickColor", n.tickColor)
            if let z = n.zone {
                var isClock = false
                if case .clock = spec.source(z) { isClock = true }
                if !isClock {
                    err("\(path).zone", "zone", "zone must name a clock data source, e.g. {\"dubai\": {\"source\": \"clock\", \"tz\": \"Asia/Dubai\"}}.")
                }
            }
        case .game(let n):
            range(&issues, "\(path).cols", n.cols, Limits.gameCols)
            range(&issues, "\(path).rows", n.rows, Limits.gameRows)
            range(&issues, "\(path).cell", n.cell, Limits.cell)
            range(&issues, "\(path).gap", n.gap, 0...Limits.cellGapMax)
            range(&issues, "\(path).speed", n.speed, Limits.gameSpeed)
            color("\(path).color", n.color)
            color("\(path).target", n.target)
            color("\(path).track", n.track)
            switch (n.kind, n.rules) {
            case (nil, nil): err(path, "game", "A game needs kind (snake or shooter) or rules (v3).")
            case (.some, .some): err(path, "game", "Use kind or rules, not both.")
            default: break
            }
            if let rules = n.rules { checkRules(rules, n.cols, n.rows, "\(path).rules", &issues) }
        case .html(let n):
            checkHtml(n, path, &issues)
        case .image(let n):
            if !matches(dataKey, n.src) {
                err("\(path).src", "image_src", "src is a key the app supplies a picture for: lowercase letters, digits and _, up to 16 chars. Links are not allowed.")
            }
            if let w = n.width { range(&issues, "\(path).width", w, Limits.box) }
            if let h = n.height { range(&issues, "\(path).height", h, Limits.box) }
            range(&issues, "\(path).radius", n.radius, 0...Limits.radiusMax)
            range(&issues, "\(path).blur", n.blur, 0...Limits.blurMax)
            color("\(path).scrim", n.scrim)
        }
    }

    /// A 0 to 1 literal or one numeric binding (progress values, grid progress).
    private static func fraction(_ spec: DotSpec, _ path: String, _ value: String, _ issues: inout [Issue]) {
        func err(_ code: String, _ msg: String) { issues.append(Issue(path: path, code: code, message: msg, severity: .error)) }
        if let literal = Double(value.trimmingCharacters(in: .whitespaces)) {
            if literal < 0 || literal > 1 { err("range", "Progress value must be between 0 and 1.") }
        } else if let b = Templates.single(value) {
            let def = Bindings.lookup(spec, b)
            if def == nil || def!.kind != .number {
                err("binding", "\(b) is not a numeric binding. Try {{battery.fraction}}, {{date.year_progress}} or a countdown's progress.")
            } else if b.field == "progress", !countdownHasFrom(spec, b.namespace) {
                err("binding", "\(b) needs a from date on data source \"\(b.namespace)\".")
            }
        } else {
            err("value", "Use a number from 0 to 1 or one numeric binding.")
        }
    }

    private static func countdownHasFrom(_ spec: DotSpec, _ ns: String) -> Bool {
        if case .countdown(let c) = spec.source(ns) { return c.from != nil }
        return false
    }

    static func template(_ spec: DotSpec, _ path: String, _ value: String, _ issues: inout [Issue]) {
        let segments: [Segment]
        do { segments = try Templates.parse(value) } catch let e as Templates.ParseError {
            issues.append(Issue(path: path, code: "binding", message: e.message, severity: .error)); return
        } catch { return }
        for case .ref(let b) in segments {
            let def = Bindings.lookup(spec, b)
            if def == nil {
                issues.append(Issue(path: path, code: "binding", message: "Unknown binding \(b). \(hint(spec, b))", severity: .error))
            } else if def!.kind == .icon {
                issues.append(Issue(path: path, code: "binding", message: "\(b) is an icon; use it in an icon node.", severity: .error))
            } else if b.field.hasPrefix("progress"), case .countdown(let c) = spec.source(b.namespace), c.from == nil {
                issues.append(Issue(path: path, code: "binding", message: "\(b) needs a from date on data source \"\(b.namespace)\".", severity: .error))
            }
        }
    }

    private static func hint(_ spec: DotSpec, _ b: Binding) -> String {
        if let defs = Bindings.globals[b.namespace] { return "Fields of \(b.namespace): \(defs.map(\.field).joined(separator: ", "))." }
        if let src = spec.source(b.namespace) { return "Fields of \(b.namespace): \(Bindings.fields(for: src).map(\.field).joined(separator: ", "))." }
        return "Namespaces: \((Bindings.globals.keys.sorted() + spec.data.map(\.key)).joined(separator: ", "))."
    }

    static func text(_ issues: inout [Issue], _ path: String, _ s: String, _ max: Int) {
        let len = s.utf16.count // Kotlin String.length counts UTF-16 units.
        if len > max { issues.append(Issue(path: path, code: "length", message: "Text is \(len) characters; the limit is \(max).", severity: .error)) }
        if matches(urlLike, s) { issues.append(Issue(path: path, code: "url", message: "Links and web addresses are not allowed in widgets.", severity: .error)) }
        if matches(controlChars, s) { issues.append(Issue(path: path, code: "control_chars", message: "Remove control characters.", severity: .error)) }
    }

    static func range(_ issues: inout [Issue], _ path: String, _ v: Int, _ r: ClosedRange<Int>) {
        if !r.contains(v) { issues.append(Issue(path: path, code: "range", message: "Must be between \(r.lowerBound) and \(r.upperBound) (got \(v)).", severity: .error)) }
    }

    static func matches(_ re: NSRegularExpression, _ s: String) -> Bool {
        re.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil
    }
}

public enum Colors {
    private static let hex = try! NSRegularExpression(pattern: "^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
    private static let ref = try! NSRegularExpression(pattern: "^(#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?|bg|fg|accent|muted)$")

    public static func isHex(_ s: String) -> Bool { DotSpecValidator.matches(hex, s) }
    public static func isRef(_ s: String) -> Bool { DotSpecValidator.matches(ref, s) }

    /// "#RRGGBB" or "#RRGGBBAA" as 0...1 components.
    public static func rgba(_ s: String) -> (r: Double, g: Double, b: Double, a: Double)? {
        guard isHex(s) else { return nil }
        let chars = Array(s.dropFirst())
        func byte(_ i: Int) -> Double { Double(Int(String(chars[i..<i + 2]), radix: 16)!) / 255 }
        return (byte(0), byte(2), byte(4), chars.count == 8 ? byte(6) : 1)
    }

    /// A theme token or hex, falling back to the theme's fg.
    public static func resolve(_ value: String, _ theme: Theme) -> (r: Double, g: Double, b: Double, a: Double) {
        let hexValue: String
        switch value {
        case "bg": hexValue = theme.bg
        case "fg": hexValue = theme.fg
        case "accent": hexValue = theme.accent
        case "muted": hexValue = theme.muted
        default: hexValue = value
        }
        return rgba(hexValue) ?? rgba(theme.fg) ?? (1, 1, 1, 1)
    }

    /// WCAG 2 contrast ratio, alpha ignored.
    public static func contrast(_ a: (r: Double, g: Double, b: Double, a: Double), _ b: (r: Double, g: Double, b: Double, a: Double)) -> Double {
        func lum(_ c: (r: Double, g: Double, b: Double, a: Double)) -> Double {
            func ch(_ v: Double) -> Double { v <= 0.03928 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(c.r) + 0.7152 * ch(c.g) + 0.0722 * ch(c.b)
        }
        let la = lum(a), lb = lum(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }
}
