import Foundation

// The JavaScript widget model, shared with Kotlin (io.github.ajeshab.dotwidget.js): what a widget
// says about itself, the phone data it can read and what a host passes in.

/// Any JSON value. Widget state, params and initialState are kept as JSON.
public enum JSONValue: Codable, Sendable, Equatable {
    case null
    case bool(Bool)
    case number(Double)
    case string(String)
    case array([JSONValue])
    case object([String: JSONValue])

    public init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null }
        else if let b = try? c.decode(Bool.self) { self = .bool(b) }
        else if let n = try? c.decode(Double.self) { self = .number(n) }
        else if let s = try? c.decode(String.self) { self = .string(s) }
        else if let a = try? c.decode([JSONValue].self) { self = .array(a) }
        else { self = .object(try c.decode([String: JSONValue].self)) }
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .null: try c.encodeNil()
        case .bool(let b): try c.encode(b)
        case .number(let n): try c.encode(n)
        case .string(let s): try c.encode(s)
        case .array(let a): try c.encode(a)
        case .object(let o): try c.encode(o)
        }
    }

    /// Compact JSON text.
    public var json: String {
        let enc = JSONEncoder()
        enc.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return (try? enc.encode(self)).flatMap { String(data: $0, encoding: .utf8) } ?? "null"
    }

    public static func parse(_ text: String) -> JSONValue? {
        try? JSONDecoder().decode(JSONValue.self, from: Data(text.utf8))
    }

    public subscript(key: String) -> JSONValue? {
        if case .object(let o) = self { return o[key] }
        return nil
    }

    public var stringValue: String? { if case .string(let s) = self { return s } else { return nil } }
    public var doubleValue: Double? { if case .number(let n) = self { return n } else { return nil } }
    public var boolValue: Bool? { if case .bool(let b) = self { return b } else { return nil } }
}

/// Something the runtime fixed or ignored, with where it was. Never fatal.
public struct ScriptWarning: Codable, Sendable, Equatable {
    public var path: String
    public var message: String
}

public enum ParamType: String, Codable, Sendable { case text, color, toggle, number, choice, date, zone, icon }

public struct ParamOption: Codable, Sendable, Equatable {
    public var value: String
    public var label: String
}

/// One editable setting, from Param.text(...), Param.color(...) and so on.
public struct ParamSpec: Codable, Sendable, Equatable {
    public var key: String
    public var type: ParamType
    public var label: String
    public var `default`: JSONValue
    public var help: String?
    public var max: Double?
    public var min: Double?
    public var step: Double?
    public var options: [ParamOption]?
    /// Param.secret: a key or token. Keep it on the phone; never publish, share or send it to an AI.
    public var secret: Bool?
    /// "url" for Param.url: an https address whose host load() may fetch from.
    public var format: String?

    public var isSecret: Bool { secret == true }
    public var isURL: Bool { format == "url" }
}

/// What a widget's api asks for, from widget({ api: ... }).
public struct ApiInfo: Codable, Sendable, Equatable {
    /// GET or POST.
    public var method: String?
    /// The address's host when it is written out in the widget.
    public var host: String?
    /// The Param.url the address starts with, when the person sets the address.
    public var urlParam: String?
    /// The names api.pick keeps from the response.
    public var picks: [String]?
    /// True when api is a function of ctx, so its address is known only when it runs.
    public var dynamic: Bool?
}

/// The lower-case host of an https address with a domain name, or nil: no IP addresses, no local
/// names, port 443 only. The same rule as the runtime's urlHost.
public func widgetURLHost(_ url: String) -> String? {
    let pattern = #"^https://([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+)(:443)?([/?#]|$)"#
    guard let re = try? NSRegularExpression(pattern: pattern),
          let m = re.firstMatch(in: url, range: NSRange(url.startIndex..., in: url)),
          let r = Range(m.range(at: 1), in: url) else { return nil }
    let h = url[r].lowercased()
    let last = h.split(separator: ".").last.map(String.init) ?? ""
    guard last.contains(where: { $0.isLetter }), h.count <= 80 else { return nil }
    for local in ["localhost", "local", "internal", "lan", "home.arpa"] where h == local || h.hasSuffix("." + local) { return nil }
    return h
}

/// What a widget says about itself in widget({ ... }).
public struct WidgetInfo: Decodable, Sendable {
    public var runtime: Int
    public var name: String
    public var description: String?
    public var sizes: [WidgetSize]
    public var params: [ParamSpec]
    public var uses: [String]
    public var hosts: [String]
    public var refresh: Int
    public var tick: Int
    public var actions: [String]
    public var hasLoad: Bool
    /// True when it declares api: a request the runtime makes on every refresh, before load().
    public var hasApi: Bool?
    /// What its api asks for, when it has one.
    public var api: ApiInfo?
    public var hasTimeline: Bool
    public var initialState: JSONValue
    public var warnings: [ScriptWarning]

    public func supports(_ size: WidgetSize) -> Bool { sizes.contains(size) }
    public func declares(_ capability: String) -> Bool { uses.contains(capability) }

    /// Params that hold a key or token: keep their values on the phone.
    public var secretParams: [ParamSpec] { params.filter(\.isSecret) }

    /// Every host load() may fetch from with these param values: hosts plus each Param.url's host.
    public func allowedHosts(_ values: [String: JSONValue]) -> [String] {
        var out = hosts
        for p in params where p.isURL {
            let v = values[p.key]?.stringValue ?? p.default.stringValue ?? ""
            if let h = widgetURLHost(v), !out.contains(h) { out.append(h) }
        }
        return out
    }
}

/// Phone data a widget reads as ctx.system. Hosts fill what iOS allows and leave the rest nil.
public struct SystemInfo: Codable, Sendable, Equatable {
    public struct Battery: Codable, Sendable, Equatable {
        public var level: Int
        public var fraction: Double
        public var charging: Bool
        public var plugged: String?
        public var saver: Bool
        public init(level: Int, charging: Bool, plugged: String? = nil, saver: Bool = false) {
            self.level = level; self.fraction = Double(level) / 100; self.charging = charging; self.plugged = plugged; self.saver = saver
        }
    }
    public struct Storage: Codable, Sendable, Equatable {
        public var totalBytes: Int64, freeBytes: Int64, usedBytes: Int64
        public var usedFraction: Double
    }
    public struct Memory: Codable, Sendable, Equatable {
        public var totalBytes: Int64
        public var availBytes: Int64?
        public var usedFraction: Double?
        public var low: Bool
    }
    public struct Network: Codable, Sendable, Equatable {
        public var connected: Bool
        /// wifi, cellular, ethernet, other or none.
        public var type: String
        public var metered: Bool
        public var vpn: Bool
    }
    public struct Power: Codable, Sendable, Equatable {
        public var saver: Bool
        /// nominal, fair, serious, critical.
        public var thermal: String
    }
    public struct Device: Codable, Sendable, Equatable {
        public var platform: String, model: String, os: String, osVersion: String
        public var uptimeMs: Int64?
    }

    public var battery: Battery?
    public var storage: Storage?
    public var memory: Memory?
    public var network: Network?
    public var power: Power?
    public var device: Device?

    public init(battery: Battery? = nil, storage: Storage? = nil, memory: Memory? = nil, network: Network? = nil,
                power: Power? = nil, device: Device? = nil) {
        self.battery = battery; self.storage = storage; self.memory = memory; self.network = network
        self.power = power; self.device = device
    }

    /// Only the parts the widget asked for.
    public func only(_ uses: [String]) -> SystemInfo {
        SystemInfo(
            battery: uses.contains("battery") ? battery : nil,
            storage: uses.contains("storage") ? storage : nil,
            memory: uses.contains("memory") ? memory : nil,
            network: uses.contains("network") ? network : nil,
            power: uses.contains("power") || uses.contains("battery") ? power : nil,
            device: uses.contains("device") ? device : nil
        )
    }

    /// Clearly sample values, for previews and tests.
    public static let sample = SystemInfo(
        battery: Battery(level: 82, charging: false),
        storage: Storage(totalBytes: 128_000_000_000, freeBytes: 41_000_000_000, usedBytes: 87_000_000_000, usedFraction: 0.68),
        memory: Memory(totalBytes: 8_000_000_000, availBytes: nil, usedFraction: nil, low: false),
        network: Network(connected: true, type: "wifi", metered: false, vpn: false),
        power: Power(saver: false, thermal: "nominal"),
        device: Device(platform: "ios", model: "iPhone", os: "iOS", osVersion: "18.0", uptimeMs: 259_200_000)
    )

    /// Phone data iPhones don't share with apps: widgets that use these get nil on iOS.
    public static let androidOnly: Set<String> = ["audio", "alarm", "dnd"]
}

public struct WidgetWeather: Codable, Sendable, Equatable {
    public var temp: Int, high: Int, low: Int
    public var condition: String, icon: String, place: String
    public init(temp: Int, high: Int, low: Int, condition: String, icon: String, place: String) {
        self.temp = temp; self.high = high; self.low = low; self.condition = condition; self.icon = icon; self.place = place
    }
}

public struct WidgetQuote: Codable, Sendable, Equatable {
    public var text: String, author: String
    public init(text: String, author: String) { self.text = text; self.author = author }
}

/// What a host knows when it runs a widget.
public struct WidgetInput: Sendable {
    public var size: WidgetSize
    public var now: Date
    public var zone: TimeZone
    public var lang: String
    public var locale: String
    public var dark: Bool
    public var fontScale: Double
    public var platform: String
    public var inApp: Bool
    public var params: [String: JSONValue]
    public var state: JSONValue?
    public var system: SystemInfo
    public var weather: WidgetWeather?
    public var quote: WidgetQuote?
    public var loadError: String?

    public init(size: WidgetSize, now: Date = Date(), zone: TimeZone = .current, lang: String = "en", locale: String = "en",
                dark: Bool = false, fontScale: Double = 1, platform: String = "ios", inApp: Bool = false,
                params: [String: JSONValue] = [:], state: JSONValue? = nil, system: SystemInfo = SystemInfo(),
                weather: WidgetWeather? = nil, quote: WidgetQuote? = nil, loadError: String? = nil) {
        self.size = size; self.now = now; self.zone = zone; self.lang = lang; self.locale = locale; self.dark = dark
        self.fontScale = fontScale; self.platform = platform; self.inApp = inApp; self.params = params; self.state = state
        self.system = system; self.weather = weather; self.quote = quote; self.loadError = loadError
    }
}

/// A drawn widget: the tree to cache and draw, and what went wrong on the way.
public struct RenderResult: Sendable {
    /// The tree, when it passed the validator.
    public var spec: DotWidgetSpec?
    /// The tree as JSON, ready to cache.
    public var json: String?
    public var issues: [Issue]
    public var warnings: [ScriptWarning]
    /// The script threw or ran too long.
    public var error: String?
    public var ok: Bool { spec != nil && error == nil }
    public func problems() -> [String] {
        (error.map { [$0] } ?? []) + issues.filter { $0.severity == .error }.map { "\($0.path) [\($0.code)] \($0.message)" }
    }
}

public struct WidgetScriptError: Error, CustomStringConvertible, Sendable {
    public let message: String
    public init(_ message: String) { self.message = message }
    public var description: String { message }
}
