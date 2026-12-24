import Foundation

// Swift copy of Resolver.kt: every platform prints the same values for the same moment.

public struct WeatherSnapshot: Codable, Sendable, Equatable {
    public var tempC: Int, highC: Int, lowC: Int
    public var condition: String
    /// sun, moon, cloud, rain, snow or bolt.
    public var icon: String
    public var place: String
    public init(tempC: Int, highC: Int, lowC: Int, condition: String, icon: String, place: String) {
        self.tempC = tempC; self.highC = highC; self.lowC = lowC; self.condition = condition; self.icon = icon; self.place = place
    }
}

public struct QuoteSnapshot: Codable, Sendable, Equatable {
    public var text: String, author: String
    public init(text: String, author: String) { self.text = text; self.author = author }
}

public struct DeviceSnapshot: Sendable {
    public var now: Date
    public var zone: TimeZone
    public var batteryLevel: Int?
    public var charging: Bool
    public var weather: WeatherSnapshot?
    public var quote: QuoteSnapshot?
    public init(now: Date, zone: TimeZone = .current, batteryLevel: Int? = nil, charging: Bool = false,
                weather: WeatherSnapshot? = nil, quote: QuoteSnapshot? = nil) {
        self.now = now; self.zone = zone; self.batteryLevel = batteryLevel; self.charging = charging
        self.weather = weather; self.quote = quote
    }
}

struct LocalDateTime {
    let date: LocalDate
    let hour: Int
    let minute: Int

    init(_ instant: Date, _ zone: TimeZone) {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = zone
        let c = cal.dateComponents([.year, .month, .day, .hour, .minute], from: instant)
        date = LocalDate(year: c.year!, month: c.month!, day: c.day!)!
        hour = c.hour!
        minute = c.minute!
    }
}

public struct BindingResolver {
    let spec: DotWidgetSpec
    let device: DeviceSnapshot
    let local: LocalDateTime
    var today: LocalDate { local.date }

    public init(spec: DotWidgetSpec, device: DeviceSnapshot) {
        self.spec = spec
        self.device = device
        local = LocalDateTime(device.now, device.zone)
    }

    /// A whole template as display text. Unknown bindings print as "".
    public func text(_ template: String) -> String {
        guard let segments = try? Templates.parse(template) else { return template }
        return segments.map { seg in
            switch seg {
            case .literal(let s): s
            case .ref(let b): value(b) ?? ""
            }
        }.joined()
    }

    /// A progress value: a literal number or one numeric binding, clamped to 0...1.
    public func fraction(_ value: String) -> Double {
        let raw = Double(value.trimmingCharacters(in: .whitespaces)) ?? Templates.single(value).flatMap(number) ?? 0
        return min(max(raw, 0), 1)
    }

    /// An icon name: a bundled name or {{weather.icon}}.
    public func icon(_ name: String) -> String {
        guard let b = Templates.single(name) else { return name }
        return value(b) ?? "cloud"
    }

    public func number(_ b: Binding) -> Double? {
        switch b.namespace {
        case "date":
            switch b.field {
            case "year_progress": return yearProgress
            case "month_progress": return monthProgress
            case "day_progress": return dayProgress
            default: return nil
            }
        case "battery":
            return b.field == "fraction" ? device.batteryLevel.map { Double($0) / 100 } : nil
        default:
            if case .countdown(let src) = spec.source(b.namespace), b.field == "progress" { return countdownProgress(src) }
            return nil
        }
    }

    public func value(_ b: Binding) -> String? {
        let f = b.field
        switch b.namespace {
        case "time": return timeField(local, f)
        case "date": return dateField(f)
        case "battery":
            switch f {
            case "level": return device.batteryLevel.map(String.init) ?? "--"
            case "fraction": return number(b).map(Self.fmt2)
            case "state": return device.charging ? "Charging" : ""
            default: return nil
            }
        case "weather":
            let w = device.weather
            switch f {
            case "temp": return w.map { String($0.tempC) } ?? "--"
            case "high": return w.map { String($0.highC) } ?? "--"
            case "low": return w.map { String($0.lowC) } ?? "--"
            case "condition": return w?.condition ?? ""
            case "place": return w?.place ?? ""
            case "icon": return w?.icon ?? "cloud"
            default: return nil
            }
        case "quote":
            switch f {
            case "text": return device.quote?.text ?? ""
            case "author": return device.quote?.author ?? ""
            default: return nil
            }
        default:
            switch spec.source(b.namespace) {
            case .countdown(let src): return countdownField(src, f)
            case .clock(let src): return clockField(src, f)
            case nil: return nil
            }
        }
    }

    private func timeField(_ t: LocalDateTime, _ f: String) -> String? {
        switch f {
        case "hm": "\(Self.pad2(t.hour)):\(Self.pad2(t.minute))"
        case "hm12": "\(Self.hour12(t.hour)):\(Self.pad2(t.minute))"
        case "ampm": t.hour < 12 ? "AM" : "PM"
        case "hour": Self.pad2(t.hour)
        case "hour12": String(Self.hour12(t.hour))
        case "minute": Self.pad2(t.minute)
        default: nil
        }
    }

    private func dateField(_ f: String) -> String? {
        let wd = today.isoWeekdayIndex
        let mo = today.month - 1
        switch f {
        case "day": return String(today.day)
        case "day2": return Self.pad2(today.day)
        case "weekday": return LocaleNames.weekdayEn[wd]
        case "weekday_short": return String(LocaleNames.weekdayEn[wd].prefix(3))
        case "month": return LocaleNames.monthEn[mo]
        case "month_short": return String(LocaleNames.monthEn[mo].prefix(3))
        case "month_num": return Self.pad2(mo + 1)
        case "year": return String(today.year)
        case "weekday_ml": return LocaleNames.weekdayMl[wd]
        case "month_ml": return LocaleNames.monthMl[mo]
        case "weekday_hi": return LocaleNames.weekdayHi[wd]
        case "month_hi": return LocaleNames.monthHi[mo]
        case "weekday_ta": return LocaleNames.weekdayTa[wd]
        case "month_ta": return LocaleNames.monthTa[mo]
        case "day_of_year": return String(today.dayOfYear)
        case "year_progress": return Self.fmt2(yearProgress)
        case "year_progress_pct": return Self.pct(yearProgress)
        case "month_progress": return Self.fmt2(monthProgress)
        case "day_progress": return Self.fmt2(dayProgress)
        case "day_progress_pct": return Self.pct(dayProgress)
        default: return nil
        }
    }

    private func countdownField(_ src: CountdownSource, _ f: String) -> String? {
        let target = LocalDate.parse(src.to)
        let days = target.map { max(today.daysUntil($0), 0) }
        switch f {
        case "days": return days.map(String.init) ?? "--"
        case "weeks": return days.map { String($0 / 7) } ?? "--"
        case "label": return src.label ?? ""
        case "date": return target.map { "\($0.day) \(LocaleNames.monthEn[$0.month - 1].prefix(3))" } ?? ""
        case "progress": return Self.fmt2(countdownProgress(src))
        case "progress_pct": return Self.pct(countdownProgress(src))
        default: return nil
        }
    }

    private func clockField(_ src: ClockSource, _ f: String) -> String? {
        guard let zone = TimeZone(identifier: src.tz) else { return "--" }
        let t = LocalDateTime(device.now, zone)
        switch f {
        case "weekday_short": return String(LocaleNames.weekdayEn[t.date.isoWeekdayIndex].prefix(3))
        case "label":
            return src.label ?? src.tz.split(separator: "/").last.map { $0.replacingOccurrences(of: "_", with: " ") } ?? src.tz
        default: return timeField(t, f)
        }
    }

    private func countdownProgress(_ src: CountdownSource) -> Double {
        guard let fromStr = src.from, let from = LocalDate.parse(fromStr), let to = LocalDate.parse(src.to) else { return 0 }
        let total = from.daysUntil(to)
        if total <= 0 { return 1 }
        return min(max(Double(from.daysUntil(today)) / Double(total), 0), 1)
    }

    private var minuteOfDay: Int { local.hour * 60 + local.minute }
    private var yearProgress: Double {
        let days = LocalDate.isLeap(today.year) ? 366.0 : 365.0
        return (Double(today.dayOfYear - 1) + Double(minuteOfDay) / 1440) / days
    }
    private var monthProgress: Double {
        let days = Double(LocalDate.daysIn(year: today.year, month: today.month))
        return (Double(today.day - 1) + Double(minuteOfDay) / 1440) / days
    }
    private var dayProgress: Double { Double(minuteOfDay) / 1440 }

    static func pad2(_ n: Int) -> String { n < 10 ? "0\(n)" : String(n) }
    static func hour12(_ h: Int) -> Int { h % 12 == 0 ? 12 : h % 12 }
    /// Matches Kotlin's ((f * 100).roundToInt() / 100.0).toString(): "0.5", "0.96", "1.0".
    static func fmt2(_ f: Double) -> String {
        let hundredths = Int((Float(f) * 100).rounded(.toNearestOrAwayFromZero))
        let v = Double(hundredths) / 100
        return v == v.rounded() ? String(format: "%.1f", v) : String(v)
    }
    static func pct(_ f: Double) -> String { String(min(max(Int(Float(f) * 100), 0), 100)) }
}

enum LocaleNames {
    static let weekdayEn = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"]
    static let monthEn = ["January", "February", "March", "April", "May", "June",
                          "July", "August", "September", "October", "November", "December"]
    static let weekdayMl = ["തിങ്കൾ", "ചൊവ്വ", "ബുധൻ", "വ്യാഴം", "വെള്ളി", "ശനി", "ഞായർ"]
    static let monthMl = ["ജനുവരി", "ഫെബ്രുവരി", "മാർച്ച്", "ഏപ്രിൽ", "മേയ്", "ജൂൺ",
                          "ജൂലൈ", "ഓഗസ്റ്റ്", "സെപ്റ്റംബർ", "ഒക്ടോബർ", "നവംബർ", "ഡിസംബർ"]
    static let weekdayHi = ["सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार"]
    static let monthHi = ["जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून",
                          "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"]
    static let weekdayTa = ["திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"]
    static let monthTa = ["ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்",
                          "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"]
}
