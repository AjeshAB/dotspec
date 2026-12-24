import Foundation
import XCTest
@testable import DotWidgetKit

/// The same samples and invalid cases the Kotlin and Rust validators are tested against.
final class ConformanceTests: XCTestCase {
    /// ios/DotWidgetKit/Tests/DotWidgetKitTests/<this file> -> repo root.
    static let repoRoot = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent()
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()

    /// The old JSON samples are kept as inputs for the converter; trees without games still validate.
    func testOldJSONWidgetsStillValidateAsTrees() throws {
        let dir = Self.repoRoot.appendingPathComponent("conformance/legacy")
        let all = try FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "json" }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
        XCTAssertEqual(all.count, 37)
        let files = try all.filter {
            let text = try String(contentsOf: $0, encoding: .utf8)
            return !text.contains("\"game\"") && !text.contains("\"html\"")
        }
        for file in files {
            let (spec, result) = DotWidgetValidator.validate(json: try Data(contentsOf: file))
            XCTAssertNotNil(spec, file.lastPathComponent)
            XCTAssertTrue(result.issues.isEmpty, "\(file.lastPathComponent): \(result.issues)")
        }
    }

    /// The dot-matrix font is copied from DotMatrixFont.kt; both must draw the same dots.
    func testDotMatrixFontMatchesKotlin() throws {
        let kt = try String(contentsOf: Self.repoRoot.appendingPathComponent(
            "kotlin/dotwidget-core/src/commonMain/kotlin/io/github/ajeshab/dotwidget/DotMatrixFont.kt"), encoding: .utf8)
        let re = try NSRegularExpression(pattern: #"'(\\'|.)' to g\(([^)]*)\)"#)
        var kotlin: [Character: [String]] = [:]
        for m in re.matches(in: kt, range: NSRange(kt.startIndex..., in: kt)) {
            var key = String(kt[Range(m.range(at: 1), in: kt)!])
            if key == "\\'" { key = "'" }
            let rows = kt[Range(m.range(at: 2), in: kt)!].split(separator: ",").map {
                $0.trimmingCharacters(in: .whitespaces).trimmingCharacters(in: CharacterSet(charactersIn: "\""))
            }
            kotlin[Character(key)] = rows
        }
        XCTAssertEqual(kotlin.count, 49)
        XCTAssertEqual(kotlin, DotMatrixFont.glyphs)
        let layout = DotMatrixFont.layout("1:2")
        XCTAssertEqual(layout.cols, 13)
        XCTAssertTrue(layout.lit[2][6])
    }

    func testV1SpecUsingV2FeaturesNeedsV2() throws {
        let json = Data(#"{"v":1,"size":"small","theme":{"pill":true},"root":{"type":"column","children":[{"type":"text","value":"a","weight":"bold"},{"type":"chart","values":[1,2]}]}}"#.utf8)
        let (_, result) = DotWidgetValidator.validate(json: json)
        XCTAssertEqual(result.errors.filter { $0.code == "version" }.map(\.path),
                       ["$.root.children[0].weight", "$.root.children[1]", "$.theme.pill"])
    }

    func testV2NodeVolatilities() throws {
        let spec = try DotWidgetSpec.parse(#"{"v":2,"size":"small","root":{"type":"column","children":[{"type":"dotmatrix","value":"{{time.hm}}"},{"type":"clock"}]}}"#)
        XCTAssertEqual(Bindings.volatilities(spec), [.minute, .clock])
        XCTAssertEqual(Geometry.handAngles(hour: 15, minute: 30).hour, 105)
        XCTAssertEqual(Geometry.handAngles(hour: 15, minute: 30).minute, 180)
    }

    func testEveryInvalidCaseFailsWithItsCode() throws {
        let data = try Data(contentsOf: Self.repoRoot.appendingPathComponent("conformance/invalid.json"))
        let cases = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [[String: Any]])
        XCTAssertGreaterThanOrEqual(cases.count, 60)
        for c in cases {
            let name = c["name"] as? String ?? "?"
            let expect = try XCTUnwrap(c["expect"] as? String)
            let spec: Data
            if let raw = c["raw"] as? String {
                spec = Data(raw.utf8)
            } else {
                spec = try JSONSerialization.data(withJSONObject: try XCTUnwrap(c["spec"]))
            }
            let (_, result) = DotWidgetValidator.validate(json: spec)
            XCTAssertFalse(result.isValid, name)
            XCTAssertTrue(result.errors.contains { $0.code == expect }, "\(name): wanted \(expect), got \(result.errors)")
        }
    }
}

final class ResolverTests: XCTestCase {
    // Friday 18 Dec 2026, 14:05 in Kochi (08:35 UTC), as in the Kotlin ResolverTest.
    let device = DeviceSnapshot(
        now: ISO8601DateFormatter().date(from: "2026-12-18T08:35:00Z")!,
        zone: TimeZone(identifier: "Asia/Kolkata")!,
        batteryLevel: 82,
        charging: true,
        weather: WeatherSnapshot(tempC: 29, highC: 31, lowC: 24, condition: "Light rain", icon: "rain", place: "Kochi"),
        quote: QuoteSnapshot(text: "Well begun is half done.", author: "Aristotle")
    )

    let spec = try! DotWidgetSpec.parse("""
    {"v":1,"size":"medium",
     "data":{"ny":{"source":"countdown","to":"2027-01-01","from":"2026-12-01","label":"New Year"},
             "dxb":{"source":"clock","tz":"Asia/Dubai","label":"Dubai"}},
     "root":{"type":"column","children":[{"type":"text","value":"{{time.hm}}"},
                                          {"type":"progress","value":"{{battery.fraction}}"}]}}
    """)

    var r: BindingResolver { BindingResolver(spec: spec, device: device) }

    func testTime() {
        XCTAssertEqual(r.text("{{time.hm}}"), "14:05")
        XCTAssertEqual(r.text("{{time.hm12}} {{time.ampm}}"), "2:05 PM")
    }

    func testDate() {
        XCTAssertEqual(r.text("{{date.weekday}} {{date.day}} {{date.month}} {{date.year}}"), "Friday 18 December 2026")
        XCTAssertEqual(r.text("{{date.weekday_ml}} {{date.month_ml}}"), "വെള്ളി ഡിസംബർ")
        XCTAssertEqual(r.text("{{date.weekday_hi}}"), "शुक्रवार")
        XCTAssertEqual(r.text("{{date.weekday_ta}}"), "வெள்ளி")
        XCTAssertEqual(r.text("{{date.day_of_year}}"), "352")
        XCTAssertEqual(r.text("{{date.month_num}}-{{date.day2}}"), "12-18")
    }

    func testProgress() {
        let year = r.fraction("{{date.year_progress}}")
        XCTAssertTrue(year > 0.96 && year < 0.97, "year progress \(year)")
        XCTAssertEqual(r.fraction("{{date.day_progress}}"), 845.0 / 1440.0, accuracy: 0.0001)
        XCTAssertEqual(r.fraction("0.5"), 0.5)
        XCTAssertEqual(r.fraction("3"), 1)
    }

    func testCountdown() {
        XCTAssertEqual(r.text("{{ny.days}} days to {{ny.label}}"), "14 days to New Year")
        XCTAssertEqual(r.text("{{ny.weeks}}"), "2")
        XCTAssertEqual(r.text("{{ny.date}}"), "1 Jan")
        XCTAssertEqual(r.fraction("{{ny.progress}}"), 17.0 / 31.0, accuracy: 0.0001)
    }

    func testWorldClock() {
        XCTAssertEqual(r.text("{{dxb.label}} {{dxb.hm}}"), "Dubai 12:35")
    }

    func testDeviceData() {
        XCTAssertEqual(r.text("{{battery.level}}% {{battery.state}}"), "82% Charging")
        XCTAssertEqual(r.fraction("{{battery.fraction}}"), 0.82, accuracy: 0.0001)
        XCTAssertEqual(r.text("{{weather.temp}}° {{weather.condition}}, {{weather.place}}"), "29° Light rain, Kochi")
        XCTAssertEqual(r.icon("{{weather.icon}}"), "rain")
        XCTAssertEqual(r.icon("heart"), "heart")
    }

    func testMissingDeviceDataShowsPlaceholders() {
        var bare = device
        bare.batteryLevel = nil
        bare.weather = nil
        XCTAssertEqual(BindingResolver(spec: spec, device: bare).text("{{battery.level}}% {{weather.temp}}°"), "--% --°")
    }

    func testTemplates() throws {
        XCTAssertEqual(Templates.bindings(in: "{{ a.b }} x "), [Binding(namespace: "a", field: "b")])
        XCTAssertThrowsError(try Templates.parse("{{a.b} }"))
        XCTAssertEqual(Templates.single(" {{battery.fraction}} "), Binding(namespace: "battery", field: "fraction"))
        XCTAssertNil(Templates.single("{{a.b}} x"))
    }

    func testVolatilities() {
        XCTAssertEqual(Bindings.volatilities(spec), [.clock, .battery])
    }
}
