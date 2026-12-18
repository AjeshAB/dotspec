import Foundation

/// A calendar date with no time zone, like kotlinx.datetime.LocalDate.
public struct LocalDate: Comparable, Hashable, Sendable {
    public let year: Int, month: Int, day: Int

    public init?(year: Int, month: Int, day: Int) {
        guard (1...12).contains(month), day >= 1, day <= LocalDate.daysIn(year: year, month: month) else { return nil }
        self.year = year; self.month = month; self.day = day
    }

    private static let iso = try! NSRegularExpression(pattern: "^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    /// "YYYY-MM-DD", rejecting impossible dates such as 2027-02-30.
    public static func parse(_ s: String) -> LocalDate? {
        guard iso.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil else { return nil }
        let p = s.split(separator: "-").compactMap { Int($0) }
        return p.count == 3 ? LocalDate(year: p[0], month: p[1], day: p[2]) : nil
    }

    public static func isLeap(_ y: Int) -> Bool { (y % 4 == 0 && y % 100 != 0) || y % 400 == 0 }

    public static func daysIn(year: Int, month: Int) -> Int {
        switch month {
        case 2: isLeap(year) ? 29 : 28
        case 4, 6, 9, 11: 30
        default: 31
        }
    }

    /// Days since 1970-01-01 (Howard Hinnant's days_from_civil).
    public var epochDay: Int {
        let y = month <= 2 ? year - 1 : year
        let era = (y >= 0 ? y : y - 399) / 400
        let yoe = y - era * 400
        let mp = (month + 9) % 12
        let doy = (153 * mp + 2) / 5 + day - 1
        let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    public func daysUntil(_ other: LocalDate) -> Int { other.epochDay - epochDay }

    public var dayOfYear: Int { LocalDate(year: year, month: 1, day: 1)!.daysUntil(self) + 1 }

    /// Monday = 0 ... Sunday = 6.
    public var isoWeekdayIndex: Int { ((epochDay % 7) + 7 + 3) % 7 }

    public static func < (a: LocalDate, b: LocalDate) -> Bool { a.epochDay < b.epochDay }
}
