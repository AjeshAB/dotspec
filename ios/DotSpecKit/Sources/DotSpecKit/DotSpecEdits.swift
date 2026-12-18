import Foundation

/// Small, checked edits to a DotSpec, so a builder screen can change one value without
/// rebuilding the whole spec. Copy of DotSpecEdits.kt: the same paths, ops and messages.
///
/// ```swift
/// let r = DotSpecEdits.apply(json, [
///     .init(op: .set, path: "$.root.children[0].rules.lives", value: 3),
///     .init(op: .add, path: "$.root.children[0].rules.when", value: ["value": "score", "at": 10, "speed": 6]),
/// ])
/// ```
public enum DotSpecEdits {
    public static let maxOps = 64

    /// set replaces or adds a value; add inserts into a list (at the index, or at the end); remove deletes.
    public enum Kind: String, Codable, Sendable { case set, add, remove }

    public struct Op {
        public var op: Kind
        public var path: String
        /// A JSON value: String, number, Bool, NSNull, [Any] or [String: Any].
        public var value: Any?
        public init(op: Kind, path: String, value: Any? = nil) { self.op = op; self.path = path; self.value = value }
    }

    public struct Result {
        public let json: Data?
        public let issues: [Issue]
        public var ok: Bool { json != nil && !issues.contains { $0.severity == .error } }
    }

    /// One step of a path: a key or a list index.
    public enum Step: Equatable { case key(String), index(Int) }

    private static let stepRe = try! NSRegularExpression(pattern: #"(?:\.([A-Za-z_][A-Za-z0-9_]*)|\[(\d{1,4})\])"#)

    /// Splits `$.a.b[2].c` into steps; nil when the path is not in that form.
    public static func parsePath(_ path: String) -> [Step]? {
        guard path.hasPrefix("$") else { return nil }
        let rest = String(path.dropFirst()) as NSString
        var out: [Step] = []
        var at = 0
        while at < rest.length {
            guard let m = stepRe.firstMatch(in: rest as String, range: NSRange(location: at, length: rest.length - at)),
                  m.range.location == at else { return nil }
            if m.range(at: 1).location != NSNotFound {
                out.append(.key(rest.substring(with: m.range(at: 1))))
            } else {
                out.append(.index(Int(rest.substring(with: m.range(at: 2)))!))
            }
            at = m.range.location + m.range.length
        }
        return out
    }

    private static func issue(_ path: String, _ code: String, _ msg: String) -> Issue {
        Issue(path: path, code: code, message: msg, severity: .error)
    }

    private struct EditError: Error { let message: String }

    public static func apply(_ specJson: Data, _ ops: [Op]) -> Result {
        if ops.count > maxOps { return Result(json: nil, issues: [issue("$", "edit", "At most \(maxOps) edits at once.")]) }
        guard var root = try? JSONSerialization.jsonObject(with: specJson, options: [.fragmentsAllowed]) else {
            return Result(json: nil, issues: [issue("$", "parse", "The spec is not JSON.")])
        }
        for (i, op) in ops.enumerated() {
            guard let steps = parsePath(op.path) else {
                return Result(json: nil, issues: [issue("ops[\(i)].path", "edit", "Paths look like $.root.children[0].color.")])
            }
            if steps.isEmpty && op.op != .set {
                return Result(json: nil, issues: [issue("ops[\(i)].path", "edit", "Only set can replace the whole spec.")])
            }
            if op.op != .remove && op.value == nil {
                return Result(json: nil, issues: [issue("ops[\(i)].value", "edit", "\(op.op.rawValue) needs a value.")])
            }
            do {
                root = try edit(root, steps[...], op)
            } catch let e as EditError {
                return Result(json: nil, issues: [issue("ops[\(i)].path", "edit", e.message)])
            } catch {
                return Result(json: nil, issues: [issue("ops[\(i)].path", "edit", "Can't apply this edit.")])
            }
        }
        guard JSONSerialization.isValidJSONObject(root),
              let out = try? JSONSerialization.data(withJSONObject: root, options: [.sortedKeys, .withoutEscapingSlashes]) else {
            return Result(json: nil, issues: [issue("$", "edit", "The result is not a JSON object.")])
        }
        return Result(json: out, issues: DotSpecValidator.validate(json: out).1.issues)
    }

    /// Edits sent as {"ops": [{"op": "set", "path": "$.theme.accent", "value": "#FF4D2E"}]}.
    public static func apply(_ specJson: Data, batch: Data) -> Result {
        let usage = issue("ops", "edit", "Edits look like {\"ops\": [{\"op\": \"set\", \"path\": \"$.theme.accent\", \"value\": \"#FF4D2E\"}]}.")
        guard let obj = (try? JSONSerialization.jsonObject(with: batch)) as? [String: Any], obj.keys.allSatisfy({ $0 == "ops" }),
              let list = obj["ops"] as? [[String: Any]] else { return Result(json: nil, issues: [usage]) }
        var ops: [Op] = []
        for o in list {
            guard o.keys.allSatisfy({ ["op", "path", "value"].contains($0) }),
                  let k = (o["op"] as? String).flatMap(Kind.init(rawValue:)), let path = o["path"] as? String
            else { return Result(json: nil, issues: [usage]) }
            ops.append(Op(op: k, path: path, value: o["value"]))
        }
        return apply(specJson, ops)
    }

    private static func edit(_ node: Any, _ steps: ArraySlice<Step>, _ op: Op) throws -> Any {
        guard let head = steps.first else { return op.value! }
        let last = steps.count == 1
        switch head {
        case .key(let name):
            guard var map = node as? [String: Any] else { throw EditError(message: "\(name) is not inside an object.") }
            if last {
                switch op.op {
                case .set: map[name] = op.value!
                case .remove: if map.removeValue(forKey: name) == nil { throw EditError(message: "There is no \(name) to remove.") }
                case .add:
                    guard let list = (map[name] ?? [Any]()) as? [Any] else { throw EditError(message: "\(name) is not a list.") }
                    map[name] = list + [op.value!]
                }
            } else {
                let child: Any
                if let c = map[name] {
                    child = c
                } else if case .key = steps[steps.startIndex + 1], op.op == .set {
                    child = [String: Any]()
                } else {
                    throw EditError(message: "There is no \(name).")
                }
                map[name] = try edit(child, steps.dropFirst(), op)
            }
            return map
        case .index(let i):
            guard var list = node as? [Any] else { throw EditError(message: "[\(i)] is not inside a list.") }
            if last {
                switch op.op {
                case .set:
                    guard list.indices.contains(i) else { throw EditError(message: "There is no item \(i).") }
                    list[i] = op.value!
                case .remove:
                    guard list.indices.contains(i) else { throw EditError(message: "There is no item \(i).") }
                    list.remove(at: i)
                case .add:
                    guard i <= list.count else { throw EditError(message: "Item \(i) is past the end.") }
                    list.insert(op.value!, at: i)
                }
            } else {
                guard list.indices.contains(i) else { throw EditError(message: "There is no item \(i).") }
                list[i] = try edit(list[i], steps.dropFirst(), op)
            }
            return list
        }
    }
}
