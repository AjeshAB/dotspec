import Foundation
import XCTest
@testable import DotSpecKit

/// v3: rule games replay the same as Kotlin and Rust, and the tap, html, edit and support APIs.
final class V3Tests: XCTestCase {
    private func sample(_ name: String) throws -> DotSpec {
        try DotSpec.parse(Data(contentsOf: ConformanceTests.repoRoot.appendingPathComponent("samples/\(name)")))
    }

    private func move(_ c: Character) -> GameMove {
        switch c {
        case "L": .left
        case "R": .right
        case "U": .up
        case "D": .down
        case "F": .fire
        default: .wait
        }
    }

    /// conformance/games.json was written by the Kotlin engine; every port must match it exactly.
    func testRuleGamesReplayLikeKotlin() throws {
        let data = try Data(contentsOf: ConformanceTests.repoRoot.appendingPathComponent("conformance/games.json"))
        let cases = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [[String: Any]])
        XCTAssertGreaterThanOrEqual(cases.count, 4)
        for c in cases {
            let name = try XCTUnwrap(c["sample"] as? String)
            let node = try XCTUnwrap(Games.find(try sample(name)), name)
            var s = Games.start(node, seed: Int64(try XCTUnwrap(c["seed"] as? Int)))
            for ch in try XCTUnwrap(c["moves"] as? String) { s = Games.step(s, node, move(ch)) }
            XCTAssertEqual(s.score, c["score"] as? Int, name)
            XCTAssertEqual(s.lives, c["lives"] as? Int, name)
            XCTAssertEqual(s.tick, c["tick"] as? Int, name)
            XCTAssertEqual(s.over, c["over"] as? Bool, name)
            XCTAssertEqual(s.won, c["won"] as? Bool, name)
            XCTAssertEqual(String(s.seed), c["rng"] as? String, name)
            XCTAssertEqual(Games.status(s, node), c["status"] as? String, name)
            let paint = Games.paint(s, node)
            let board = (0..<s.rows).map { r in (0..<s.cols).map { String(paint[r * s.cols + $0]) }.joined() }
            XCTAssertEqual(board, c["board"] as? [String], name)
            XCTAssertTrue(Games.matches(s, node), name)
            XCTAssertEqual(Games.decode(Games.encode(s)), s, name)
        }
    }

    func testRuleGameButtonsAndPalette() throws {
        let shooter = try XCTUnwrap(Games.find(try sample("33-large-rules-shooter.json")))
        XCTAssertTrue(Games.moves(shooter).contains(.fire))
        XCTAssertEqual(Games.palette(shooter).count, shooter.rules?.things.count)
        let snake = try XCTUnwrap(Games.find(try sample("32-large-rules-snake.json")))
        XCTAssertEqual(Games.moves(snake), [.left, .up, .down, .right])
        XCTAssertFalse(Games.matches(Games.start(shooter), snake))
    }

    func testTapChecks() throws {
        let bad = Data(#"{"v":3,"size":"small","tap":{"do":"app","ios":"https"},"root":{"type":"text","value":"a"}}"#.utf8)
        let (_, r) = DotSpecValidator.validate(json: bad)
        XCTAssertTrue(r.errors.contains { $0.code == "tap" && $0.path == "$.tap.ios" })
        let v2 = Data(#"{"v":2,"size":"small","tap":{"do":"sheet","title":"Hi"},"root":{"type":"text","value":"a"}}"#.utf8)
        let (spec, r2) = DotSpecValidator.validate(json: v2)
        XCTAssertTrue(r2.errors.contains { $0.code == "version" && $0.path == "$.tap" })
        XCTAssertEqual(Versions.required(try XCTUnwrap(spec)), 3)
    }

    func testHtmlChecksAndPage() throws {
        let bad = Data(#"{"v":3,"size":"medium","root":{"type":"html","html":"<b>hi</b><script>x()</script>","js":"fetch('/x')"}}"#.utf8)
        let (_, r) = DotSpecValidator.validate(json: bad)
        XCTAssertTrue(r.errors.contains { $0.code == "html" && $0.path == "$.root.html" })
        XCTAssertTrue(r.errors.contains { $0.code == "html" && $0.path == "$.root.js" })
        XCTAssertFalse(HtmlPage.hasLink("a();\n// note", js: true))
        XCTAssertTrue(HtmlPage.hasLink("url(//x.io)", js: false))

        let ok = try DotSpec.parse(#"{"v":3,"size":"medium","root":{"type":"html","html":"<b>hi</b>","label":"Hi"}}"#)
        XCTAssertTrue(DotSpecValidator.validate(ok).isValid)
        guard case .html(let node) = ok.root else { return XCTFail("not html") }
        let page = HtmlPage.document(node, ok.theme)
        XCTAssertTrue(page.contains(HtmlPage.csp))
        XCTAssertTrue(page.contains("<b>hi</b>"))
        XCTAssertEqual(HtmlPage.readTap(ok, #"{"do":"sheet","title":"Hello"}"#)?.kind, .sheet)
        XCTAssertNil(HtmlPage.readTap(ok, #"{"do":"app","ios":"tel"}"#))
        XCTAssertNil(HtmlPage.readTap(ok, #"{"do":"sheet","url":"x"}"#))
    }

    func testEdits() throws {
        let json = Data(#"{"v":2,"size":"small","root":{"type":"column","children":[{"type":"text","value":"a"}]}}"#.utf8)
        XCTAssertEqual(DotSpecEdits.parsePath("$.root.children[0].value"), [.key("root"), .key("children"), .index(0), .key("value")])
        XCTAssertNil(DotSpecEdits.parsePath("root.x"))
        let r = DotSpecEdits.apply(json, [
            .init(op: .set, path: "$.root.children[0].value", value: "b"),
            .init(op: .add, path: "$.root.children", value: ["type": "text", "value": "c"]),
            .init(op: .set, path: "$.theme.accent", value: "#00FF00"),
        ])
        XCTAssertTrue(r.ok, "\(r.issues)")
        let spec = try DotSpec.parse(try XCTUnwrap(r.json))
        XCTAssertEqual(spec.root.container?.children.count, 2)
        XCTAssertEqual(spec.theme.accent, "#00FF00")
        let missing = DotSpecEdits.apply(json, [.init(op: .remove, path: "$.root.children[5]")])
        XCTAssertEqual(missing.issues.first?.code, "edit")
        let batch = DotSpecEdits.apply(json, batch: Data(#"{"ops":[{"op":"set","path":"$.v","value":3}]}"#.utf8))
        XCTAssertTrue(batch.ok)
    }

    func testSupportReport() throws {
        let game = Support.of(try sample("32-large-rules-snake.json"))
        XCTAssertEqual(game.ios.home, .turns)
        XCTAssertEqual(game.android.app, .live)
        let app = try DotSpec.parse(#"{"v":3,"size":"small","tap":{"do":"app","android":"com.spotify.music"},"root":{"type":"text","value":"a"}}"#)
        let s = Support.of(app)
        XCTAssertTrue(s.android.full)
        XCTAssertFalse(s.ios.full)
        XCTAssertEqual(s.ios.notes, ["Opens an app only on Android"])
    }
}
