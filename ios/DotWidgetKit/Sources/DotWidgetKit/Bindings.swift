import Foundation

// Swift copy of Bindings.kt.

public enum BindingKind: Sendable { case text, number, icon }
public enum Volatility: Sendable { case staticValue, clock, minute, daily, battery, network }

public struct BindingDef: Sendable {
    public let field: String
    public let kind: BindingKind
    public let volatility: Volatility
    init(_ field: String, _ kind: BindingKind, _ volatility: Volatility) {
        self.field = field; self.kind = kind; self.volatility = volatility
    }
}

public struct Binding: Hashable, Sendable, CustomStringConvertible {
    public let namespace: String
    public let field: String
    public var description: String { "{{\(namespace).\(field)}}" }
}

public enum Segment: Sendable {
    case literal(String)
    case ref(Binding)
}

public enum Bindings {
    public static let globals: [String: [BindingDef]] = [
        "time": [
            .init("hm", .text, .clock), .init("hm12", .text, .clock), .init("ampm", .text, .clock),
            .init("hour", .text, .clock), .init("hour12", .text, .clock), .init("minute", .text, .clock),
        ],
        "date": [
            .init("day", .text, .daily), .init("day2", .text, .daily), .init("weekday", .text, .daily),
            .init("weekday_short", .text, .daily), .init("month", .text, .daily), .init("month_short", .text, .daily),
            .init("month_num", .text, .daily), .init("year", .text, .daily),
            .init("weekday_ml", .text, .daily), .init("month_ml", .text, .daily),
            .init("weekday_hi", .text, .daily), .init("month_hi", .text, .daily),
            .init("weekday_ta", .text, .daily), .init("month_ta", .text, .daily),
            .init("day_of_year", .text, .daily),
            .init("year_progress", .number, .daily), .init("year_progress_pct", .text, .daily),
            .init("month_progress", .number, .daily),
            .init("day_progress", .number, .minute), .init("day_progress_pct", .text, .minute),
        ],
        "battery": [.init("level", .text, .battery), .init("fraction", .number, .battery), .init("state", .text, .battery)],
        "weather": [
            .init("temp", .text, .network), .init("high", .text, .network), .init("low", .text, .network),
            .init("condition", .text, .network), .init("place", .text, .network), .init("icon", .icon, .network),
        ],
        "quote": [.init("text", .text, .network), .init("author", .text, .network)],
    ]

    static let countdownFields: [BindingDef] = [
        .init("days", .text, .daily), .init("weeks", .text, .daily), .init("label", .text, .staticValue),
        .init("date", .text, .staticValue), .init("progress", .number, .daily), .init("progress_pct", .text, .daily),
    ]

    static let clockFields: [BindingDef] = [
        .init("hm", .text, .clock), .init("hm12", .text, .clock), .init("ampm", .text, .clock),
        .init("weekday_short", .text, .daily), .init("label", .text, .staticValue),
    ]

    public static func fields(for source: DataSource) -> [BindingDef] {
        switch source { case .countdown: countdownFields; case .clock: clockFields }
    }

    public static func lookup(_ spec: DotWidgetSpec, _ b: Binding) -> BindingDef? {
        if let defs = globals[b.namespace] { return defs.first { $0.field == b.field } }
        guard let src = spec.source(b.namespace) else { return nil }
        return fields(for: src).first { $0.field == b.field }
    }

    /// Which refresh triggers a spec needs; the widget timeline uses this.
    public static func volatilities(_ spec: DotWidgetSpec) -> Set<Volatility> {
        var out = Set<Volatility>()
        func scan(_ s: String) { Templates.bindings(in: s).forEach { if let d = lookup(spec, $0) { out.insert(d.volatility) } } }
        spec.root.walk { node, _ in
            switch node {
            case .text(let t): scan(t.value)
            case .icon(let i): scan(i.name)
            case .progress(let p): scan(p.value)
            case .grid(let g): if let p = g.progress { scan(p) }
            case .dotmatrix(let d):
                // A drawn clock is not the system clock: it changes only when the widget redraws.
                Templates.bindings(in: d.value).forEach {
                    if let def = lookup(spec, $0) { out.insert(def.volatility == .clock ? .minute : def.volatility) }
                }
            case .clock: out.insert(.clock)
            default: break
            }
        }
        return out
    }
}

public enum Templates {
    struct ParseError: Error { let message: String }

    // Kotlin's \s is ASCII whitespace; spell it out so ICU's Unicode \s doesn't widen it.
    private static let regex = try! NSRegularExpression(
        pattern: #"\{\{[ \t\n\x{0B}\f\r]*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)[ \t\n\x{0B}\f\r]*\}\}"#
    )

    private static func matches(_ s: String) -> [(range: Range<String.Index>, binding: Binding)] {
        let ns = s as NSString
        return regex.matches(in: s, range: NSRange(location: 0, length: ns.length)).compactMap { m in
            guard let r = Range(m.range, in: s), let a = Range(m.range(at: 1), in: s), let b = Range(m.range(at: 2), in: s) else { return nil }
            return (r, Binding(namespace: String(s[a]), field: String(s[b])))
        }
    }

    static func parse(_ template: String) throws -> [Segment] {
        var out: [Segment] = []
        var last = template.startIndex
        func literal(_ t: Substring) throws {
            if t.contains("{{") || t.contains("}}") {
                throw ParseError(message: "Malformed binding near \"\(t.prefix(24))\". Use {{namespace.field}}.")
            }
            out.append(.literal(String(t)))
        }
        for m in matches(template) {
            if m.range.lowerBound > last { try literal(template[last..<m.range.lowerBound]) }
            out.append(.ref(m.binding))
            last = m.range.upperBound
        }
        if last < template.endIndex { try literal(template[last...]) }
        return out
    }

    public static func bindings(in template: String) -> [Binding] { matches(template).map(\.binding) }

    /// The value is exactly one binding, e.g. "{{battery.fraction}}".
    public static func single(_ value: String) -> Binding? {
        let t = value.trimmingCharacters(in: .whitespaces)
        let all = matches(t)
        guard all.count == 1, all[0].range == t.startIndex..<t.endIndex else { return nil }
        return all[0].binding
    }
}
