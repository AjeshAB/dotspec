import Foundation
import XCTest
@testable import DotSpecKit

final class AutoFixTests: XCTestCase {
    func testFixesNearlyRightSpecUntilItValidates() throws {
        let long = String(repeating: "a", count: 130)
        let twelve = (0..<12).map { _ in #"{"type":"shape","size":90}"# }.joined(separator: ",")
        let json = Data("""
        {"v":7,"size":"medium","theme":{"radius":40},
         "root":{"type":"column","padding":50,"gap":-3,"children":[
           {"type":"text","value":"\(long)","maxLines":9},
           {"type":"progress","value":"1.5","size":400,"thickness":1},
           {"type":"icon","name":"sun","size":2},
           {"type":"spacer","size":99},
           {"type":"stack","padding":40,"radius":64,"children":[{"type":"shape","shape":"rect","width":0,"height":500}]},
           {"type":"row","children":[\(twelve)]}
         ]}}
        """.utf8)

        let (_, before) = DotSpecValidator.validate(json: json)
        XCTAssertFalse(before.isValid)

        let result = DotSpecAutoFix.fix(json: json)
        let (spec, after) = DotSpecValidator.validate(json: result.json)
        XCTAssertNotNil(spec)
        XCTAssertTrue(after.isValid, "\(after.errors)")

        for expected in [
            "$.v set to 1",
            "$.theme.radius clamped 40 -> 32",
            "$.root.padding clamped 50 -> 32",
            "$.root.gap clamped -3 -> 0",
            "$.root.children[0].value truncated to 120 characters",
            "$.root.children[0].maxLines clamped 9 -> 4",
            "$.root.children[1].value clamped 1.5 -> 1.0",
            "$.root.children[1].size clamped 400 -> 160",
            "$.root.children[1].thickness clamped 1 -> 2",
            "$.root.children[2].size clamped 2 -> 12",
            "$.root.children[3].size clamped 99 -> 48",
            "$.root.children[4].padding clamped 40 -> 32",
            "$.root.children[4].radius clamped 64 -> 32",
            "$.root.children[4].children[0].width clamped 0 -> 1",
            "$.root.children[4].children[0].height clamped 500 -> 320",
            "$.root.children[5].children dropped 2 extra children",
            "$.root.children[5].children[0].size clamped 90 -> 64",
        ] {
            XCTAssertTrue(result.fixes.contains(expected), "missing \"\(expected)\" in \(result.fixes)")
        }
        XCTAssertEqual(spec?.root.container?.children.last?.container?.children.count, Limits.maxChildren)
    }

    func testTruncationKeepsSurrogatePairsWhole() throws {
        let value = String(repeating: "a", count: 119) + "😀b"
        let json = Data(#"{"size":"small","root":{"type":"text","value":"\#(value)"}}"#.utf8)
        let result = DotSpecAutoFix.fix(json: json)
        let root = try DotSpec.parse(result.json).root
        guard case .text(let t) = root else { return XCTFail("not text") }
        XCTAssertEqual(t.value, String(repeating: "a", count: 119))
    }

    func testValidSamplesAreLeftByteForByte() throws {
        let dir = ConformanceTests.repoRoot.appendingPathComponent("samples")
        let files = try FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "json" }
        XCTAssertFalse(files.isEmpty)
        for file in files {
            let data = try Data(contentsOf: file)
            let result = DotSpecAutoFix.fix(json: data)
            XCTAssertEqual(result.fixes, [], file.lastPathComponent)
            XCTAssertEqual(result.json, data, file.lastPathComponent)
        }
    }

    func testLeavesWhatItCannotFixForTheValidator() {
        let notJSON = Data("not json".utf8)
        XCTAssertEqual(DotSpecAutoFix.fix(json: notJSON).json, notJSON)
        // An unknown node type and a fractional number are parse errors, not fixes.
        let json = Data(#"{"size":"small","root":{"type":"video","padding":12.5}}"#.utf8)
        let result = DotSpecAutoFix.fix(json: json)
        XCTAssertEqual(result.fixes, [])
        XCTAssertFalse(DotSpecValidator.validate(json: result.json).1.isValid)
    }
}
