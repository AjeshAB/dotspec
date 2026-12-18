import Foundation
import XCTest
@testable import DotSpecKit

final class GamesTests: XCTestCase {
    private func validate(_ json: String) -> ValidationResult { DotSpecValidator.validate(json: Data(json.utf8)).1 }

    func testGameNodesAreV2AndOneAtMost() {
        XCTAssertTrue(validate(#"{"v":2,"size":"medium","root":{"type":"column","children":[{"type":"game","kind":"snake"}]}}"#).isValid)
        XCTAssertEqual(validate(#"{"v":1,"size":"medium","root":{"type":"game","kind":"snake"}}"#).errors.map(\.code), ["version"])
        let two = validate(#"{"v":2,"size":"medium","root":{"type":"row","children":[{"type":"game","kind":"snake"},{"type":"game","kind":"shooter"}]}}"#)
        XCTAssertTrue(two.errors.contains { $0.code == "games" })
        let big = #"{"v":2,"size":"medium","root":{"type":"game","kind":"shooter","cols":40,"rows":2,"speed":11}}"#
        XCTAssertEqual(validate(big).errors.filter { $0.code == "range" }.count, 3)
        let fixed = DotSpecAutoFix.fix(json: Data(big.utf8)).json
        XCTAssertTrue(DotSpecValidator.validate(json: fixed).1.isValid)
    }

    func testSnakeMovesWrapsAndCannotReverse() {
        let s = Games.start(kind: .snake, cols: 10, rows: 6, seed: 7)
        XCTAssertEqual(s.snake.first, GameCell(5, 3))
        let right = Games.step(s, .wait)
        XCTAssertEqual(right.snake.first, GameCell(6, 3))
        XCTAssertEqual(Games.step(right, .left).snake.first, GameCell(7, 3))
        var up = Games.step(right, .up)
        for _ in 0..<3 { up = Games.step(up, .wait) }
        XCTAssertEqual(up.snake.first, GameCell(6, 5))
    }

    func testSnakeEatsAndEnds() {
        var s = Games.start(kind: .snake, cols: 10, rows: 6, seed: 7)
        s.food = GameCell(6, 3)
        let ate = Games.step(s, .right)
        XCTAssertEqual(ate.score, 1)
        XCTAssertEqual(ate.snake.count, 4)

        var loop = Games.start(kind: .snake, cols: 10, rows: 6)
        loop.snake = [GameCell(5, 3), GameCell(5, 4), GameCell(6, 4), GameCell(6, 3), GameCell(6, 2)]
        loop.dir = .up
        loop.next = .up
        loop.score = 4
        loop.food = GameCell(0, 0)
        let over = Games.step(loop, .right)
        XCTAssertTrue(over.over)
        XCTAssertEqual(over.best, 4)
        let again = Games.step(over, .up)
        XCTAssertFalse(again.over)
        XCTAssertEqual(again.best, 4)
    }

    func testShooterShoots() {
        var s = Games.start(kind: .shooter, cols: 8, rows: 8, seed: 3)
        XCTAssertEqual(s.ship, 4)
        XCTAssertEqual(s.lives, 3)
        s.enemies = [GameCell(4, 2)]
        s = Games.step(s, .fire)
        s = Games.step(s, .wait)
        s = Games.step(s, .wait)
        XCTAssertEqual(s.score, 1)
        for _ in 0..<10 { s = Games.steer(s, .left) }
        XCTAssertEqual(s.ship, 0)
    }

    func testRandomNumbersMatchKotlin() {
        // Same values as GamesTest.kt.
        var seed: Int64 = 1
        var out: [Int] = []
        for _ in 0..<5 {
            let (n, next) = Games.random(seed, 100)
            out.append(n)
            seed = next
        }
        XCTAssertEqual(out, [74, 53, 96, 70, 34])
    }

    func testReadsKotlinState() {
        let kotlin = #"{"kind":"snake","cols":8,"rows":5,"seed":-123,"score":2,"snake":[{"x":4,"y":2},{"x":3,"y":2}],"dir":"UP","next":"LEFT","food":{"x":0,"y":1}}"#
        let s = Games.decode(kotlin)
        XCTAssertEqual(s?.score, 2)
        XCTAssertEqual(s?.next, .left)
        XCTAssertEqual(s?.seed, -123)
        XCTAssertEqual(Games.decode(Games.encode(s!)), s)
        XCTAssertEqual(Games.cells(s!)[2 * 8 + 4], .head)
    }
}
