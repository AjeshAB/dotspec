import Foundation
import XCTest
@testable import DotWidgetKit

/// conformance/resolve.json: every renderer must print exactly these values.
final class ResolveConformanceTests: XCTestCase {
    func testBindingResolutionMatchesConformanceFile() throws {
        let url = ConformanceTests.repoRoot.appendingPathComponent("conformance/resolve.json")
        let root = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
        let cases = try XCTUnwrap(root["cases"] as? [[String: Any]])
        XCTAssertFalse(cases.isEmpty)
        for c in cases {
            let name = c["name"] as? String ?? "?"
            let data = try JSONSerialization.data(withJSONObject: c["data"] ?? [String: Any]())
            let specJSON = #"{"v":1,"size":"medium","data":"# + String(decoding: data, as: UTF8.self)
                + #","root":{"type":"text","value":"x"}}"#
            let spec = try DotWidgetSpec.parse(specJSON)
            let r = BindingResolver(spec: spec, device: try device(XCTUnwrap(c["device"] as? [String: Any])))
            for (template, want) in c["text"] as? [String: String] ?? [:] {
                XCTAssertEqual(r.text(template), want, "\(name): text \(template)")
            }
            for (value, want) in c["fraction"] as? [String: Double] ?? [:] {
                XCTAssertEqual(r.fraction(value), want, accuracy: 0.001, "\(name): fraction \(value)")
            }
            for (value, want) in c["icon"] as? [String: String] ?? [:] {
                XCTAssertEqual(r.icon(value), want, "\(name): icon \(value)")
            }
        }
    }

    private func device(_ d: [String: Any]) throws -> DeviceSnapshot {
        let now = try XCTUnwrap(ISO8601DateFormatter().date(from: XCTUnwrap(d["now"] as? String)))
        let zone = try XCTUnwrap(TimeZone(identifier: XCTUnwrap(d["zone"] as? String)))
        var weather: WeatherSnapshot?
        if let w = d["weather"] as? [String: Any] {
            weather = WeatherSnapshot(
                tempC: w["tempC"] as! Int, highC: w["highC"] as! Int, lowC: w["lowC"] as! Int,
                condition: w["condition"] as! String, icon: w["icon"] as! String, place: w["place"] as! String
            )
        }
        var quote: QuoteSnapshot?
        if let q = d["quote"] as? [String: Any] {
            quote = QuoteSnapshot(text: q["text"] as! String, author: q["author"] as! String)
        }
        return DeviceSnapshot(
            now: now, zone: zone,
            batteryLevel: d["batteryLevel"] as? Int,
            charging: d["charging"] as? Bool ?? false,
            weather: weather, quote: quote
        )
    }
}

final class CatalogTests: XCTestCase {
    func testLoadsEverySample() {
        let entries = SpecCatalog.load(directory: ConformanceTests.repoRoot.appendingPathComponent("conformance/legacy"))
        XCTAssertEqual(entries.count, 32)
        XCTAssertEqual(SpecCatalog.title("07-small-neon-time"), "Small neon time")
    }

    func testTimelineDates() throws {
        let clock = try DotWidgetSpec.parse(#"{"v":1,"size":"small","root":{"type":"text","value":"{{time.hm}}"}}"#)
        let daily = try DotWidgetSpec.parse(#"{"v":1,"size":"small","root":{"type":"text","value":"{{date.day}}"}}"#)
        XCTAssertEqual(DotWidgetTimeline.entryDates(for: clock).count, 60)
        XCTAssertEqual(DotWidgetTimeline.entryDates(for: daily).count, 4)
    }
}
