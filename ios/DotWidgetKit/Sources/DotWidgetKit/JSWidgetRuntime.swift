#if canImport(JavaScriptCore)
import Foundation
import JavaScriptCore

/// One request from a widget, already checked: https, an allowed host, safe headers, a small body.
public struct FetchRequest: Sendable {
    public var url: URL
    /// GET or POST.
    public var method: String
    public var headers: [String: String]
    /// The body for POST, at most JSWidgetSession.maxRequestBody characters.
    public var body: String?
    public init(url: URL, method: String = "GET", headers: [String: String] = [:], body: String? = nil) {
        self.url = url; self.method = method; self.headers = headers; self.body = body
    }
}

/// What a host lets a widget reach.
public protocol WidgetHost: Sendable {
    /// Fetches an https URL whose host the widget may reach (checked before this is called).
    func fetch(url: URL, headers: [String: String]) async -> (status: Int, body: String, error: String?)
    /// Sends a GET or a POST. Hosts that only implement the GET fetch keep working for GET.
    func fetch(_ request: FetchRequest) async -> (status: Int, body: String, error: String?)
    func log(_ message: String)
}

public extension WidgetHost {
    func fetch(url: URL, headers: [String: String]) async -> (status: Int, body: String, error: String?) {
        (0, "", "This host gives widgets no network.")
    }
    func fetch(_ request: FetchRequest) async -> (status: Int, body: String, error: String?) {
        if request.method == "GET" && request.body == nil { return await fetch(url: request.url, headers: request.headers) }
        return (0, "", "This host can't send \(request.method) requests for widgets.")
    }
    func log(_ message: String) {}
}

/// No network, no logs.
public struct NoWidgetHost: WidgetHost { public init() {} }

/// Fetches with URLSession: GET or POST, no redirects to other hosts, no cookies, small bodies.
public struct URLSessionWidgetHost: WidgetHost {
    public init() {}
    public func fetch(url: URL, headers: [String: String]) async -> (status: Int, body: String, error: String?) {
        await fetch(FetchRequest(url: url, headers: headers))
    }
    public func fetch(_ request: FetchRequest) async -> (status: Int, body: String, error: String?) {
        var req = URLRequest(url: request.url, timeoutInterval: 8)
        req.httpMethod = request.method
        req.httpShouldHandleCookies = false
        req.cachePolicy = .reloadIgnoringLocalCacheData
        req.setValue("DotWidget-Widget", forHTTPHeaderField: "User-Agent")
        request.headers.forEach { req.setValue($0.value, forHTTPHeaderField: $0.key) }
        if let body = request.body { req.httpBody = Data(body.utf8) }
        do {
            let (data, response) = try await URLSession.shared.data(for: req, delegate: NoRedirects())
            let code = (response as? HTTPURLResponse)?.statusCode ?? 0
            let body = String(decoding: data.prefix(JSWidgetSession.maxBody), as: UTF8.self)
            return (code, body, nil)
        } catch {
            return (0, "", error.localizedDescription)
        }
    }
}

private final class NoRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

/// Runs one JavaScript widget in JavaScriptCore: load it once, then render, run actions, load and
/// read its timeline as often as needed, and let it go. Same entry points and results as the
/// Kotlin WidgetSession, with the same runtime (RuntimeScripts.dotwidget).
///
/// JavaScriptCore has no public memory or time limit, so this session runs JavaScript on its own
/// queue and gives up on a call that takes longer than `timeout`; servers check widgets with the
/// QuickJS checker (which has hard limits) before they reach phones.
public final class JSWidgetSession: @unchecked Sendable {
    public static let maxBody = 256 * 1024
    public static let maxFetches = 4
    public static let maxRequestBody = 16 * 1024
    // Authorization is allowed: widgets send the person's own key (a Param.secret) to their API.
    private static let blockedHeaders: Set<String> = [
        "cookie", "host", "proxy-authorization", "content-length", "connection", "transfer-encoding", "te", "upgrade", "trailer",
    ]

    public let info: WidgetInfo
    public var timeout: TimeInterval = 2

    private let context: JSContext
    private let queue: DispatchQueue
    private let host: WidgetHost

    /// Loads the runtime and [source]. Throws when the script doesn't load or never calls widget().
    public init(source: String, host: WidgetHost = NoWidgetHost()) throws {
        guard let ctx = JSContext() else { throw WidgetScriptError("JavaScriptCore is not available.") }
        context = ctx
        self.host = host
        let queue = DispatchQueue(label: "dotwidget.js")
        self.queue = queue
        var info: WidgetInfo?
        var failure: String?
        let box = Box()
        ctx.exceptionHandler = { _, ex in box.error = JSWidgetSession.describe(ex) }
        let inputFn: @convention(block) () -> String = { box.input }
        let logFn: @convention(block) (String) -> Void = { m in box.host?.log(String(m.prefix(500))) }
        let partsFn: @convention(block) (Double, String) -> String = { ms, zone in JSWidgetSession.dateParts(ms, zone) }
        let fetchFn: @convention(block) (String, String, JSValue, JSValue) -> Void = { url, opts, resolve, _ in
            box.fetch(url: url, options: opts) { json in
                box.queue?.async { _ = resolve.call(withArguments: [json]) }
            }
        }
        ctx.setObject(unsafeBitCast(inputFn, to: AnyObject.self), forKeyedSubscript: "__h_input" as NSString)
        ctx.setObject(unsafeBitCast(logFn, to: AnyObject.self), forKeyedSubscript: "__h_log" as NSString)
        ctx.setObject(unsafeBitCast(partsFn, to: AnyObject.self), forKeyedSubscript: "__h_dateParts" as NSString)
        ctx.setObject(unsafeBitCast(fetchFn, to: AnyObject.self), forKeyedSubscript: "__h_fetch" as NSString)
        ctx.evaluateScript("""
            globalThis.__host = { input: __h_input, log: __h_log, dateParts: __h_dateParts,
              fetch: (url, opts) => new Promise((resolve, reject) => __h_fetch(url, opts, resolve, reject)) };
            """)
        box.host = host
        box.queue = queue
        self.box = box
        ctx.evaluateScript(RuntimeScripts.dotwidget, withSourceURL: URL(string: "dotwidget.js"))
        if let e = box.error { throw WidgetScriptError("runtime: \(e)") }
        ctx.evaluateScript(source, withSourceURL: URL(string: "widget.js"))
        if let e = box.error { failure = "The script failed to load: \(e)" }
        if failure == nil {
            let raw = ctx.evaluateScript("__dotwidget.inspect()")?.toString()
            if let e = box.error { failure = e }
            else if let raw, let data = raw.data(using: .utf8) {
                do { info = try JSONDecoder().decode(WidgetInfo.self, from: data) } catch { failure = "inspect: \(error)" }
            }
        }
        if let failure { throw WidgetScriptError(failure) }
        guard let info else { throw WidgetScriptError("The widget said nothing about itself.") }
        self.info = info
        box.info = info
        box.uses = info.uses
    }

    private var box: Box!

    /// One readable line for a JavaScript error, with where it happened in the widget's own
    /// script, like "SyntaxError: Unexpected token ')' (widget.js line 67, column 7)". Matches
    /// the Kotlin runtime, so the code editor and the AI maker's retry can point at the line.
    static func describe(_ ex: JSValue?) -> String? {
        guard let ex, !ex.isUndefined else { return nil }
        let text = ex.toString() ?? "The widget's script failed."
        guard let url = ex.objectForKeyedSubscript("sourceURL"), url.isString,
              url.toString().hasSuffix("widget.js"),
              let line = ex.objectForKeyedSubscript("line"), line.isNumber, line.toInt32() > 0 else { return text }
        var at = "widget.js line \(line.toInt32())"
        if let column = ex.objectForKeyedSubscript("column"), column.isNumber, column.toInt32() > 0 {
            at += ", column \(column.toInt32())"
        }
        return "\(text) (\(at))"
    }

    /// State shared with the JavaScript callbacks.
    private final class Box: @unchecked Sendable {
        var input = "{}"
        var error: String?
        var host: WidgetHost?
        var info: WidgetInfo?
        var params: [String: JSONValue] = [:]
        var uses: [String] = []
        var fetches = 0
        var queue: DispatchQueue?

        func fetch(url: String, options: String, done: @escaping (String) -> Void) {
            func fail(_ m: String) { done(#"{"error":"# + JSWidgetSession.quote(m) + "}") }
            guard let u = URL(string: url), u.scheme == "https", let h = u.host?.lowercased(), u.port == nil || u.port == 443 else {
                return fail("Widgets fetch https addresses only.")
            }
            guard widgetURLHost(url) == h, info?.allowedHosts(params).contains(h) == true else {
                return fail("\(h) is not one of the hosts this widget may reach.")
            }
            fetches += 1
            guard fetches <= JSWidgetSession.maxFetches else { return fail("At most \(JSWidgetSession.maxFetches) fetches per load.") }
            let opts: [String: JSONValue]
            if case .object(let o)? = JSONValue.parse(options) { opts = o } else { opts = [:] }
            let method = (opts["method"]?.stringValue ?? "GET").uppercased()
            guard method == "GET" || method == "POST" else { return fail("Widgets can GET or POST (got \(method)).") }
            let body = opts["body"]?.stringValue
            if body != nil && method == "GET" { return fail("A GET request has no body.") }
            if let body, body.count > JSWidgetSession.maxRequestBody { return fail("A request body is at most \(JSWidgetSession.maxRequestBody) characters.") }
            var headers: [String: String] = [:]
            if case .object(let hs)? = opts["headers"] {
                for (k, v) in hs where !JSWidgetSession.blockedHeaders.contains(k.lowercased()) && JSWidgetSession.isHeaderName(k) {
                    let value = v.stringValue ?? ""
                    if !value.contains("\r") && !value.contains("\n") { headers[k] = value }
                }
            }
            let host = self.host ?? NoWidgetHost()
            let request = FetchRequest(url: u, method: method, headers: headers, body: body)
            Task {
                let r = await host.fetch(request)
                if let e = r.error { fail(e); return }
                done(#"{"status":"# + String(r.status) + #","body":"# + JSWidgetSession.quote(String(r.body.prefix(JSWidgetSession.maxBody))) + "}")
            }
        }
    }

    static func isHeaderName(_ name: String) -> Bool {
        guard !name.isEmpty, name.count <= 64 else { return false }
        let allowed = Set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&'*+.^_`|~-")
        return name.allSatisfy { allowed.contains($0) }
    }

    // MARK: Entry points

    /// Draws one size. The tree is validated before it is returned.
    public func render(_ input: WidgetInput) -> RenderResult {
        let raw: String
        do { raw = try call("__dotwidget.render()", input: input) } catch {
            return RenderResult(spec: nil, json: nil, issues: [], warnings: [], error: "\(error)")
        }
        guard case .object(let obj)? = JSONValue.parse(raw), let tree = obj["spec"] else {
            return RenderResult(spec: nil, json: nil, issues: [], warnings: [], error: "render returned no tree.")
        }
        let warnings = Self.warnings(obj["warnings"])
        let json = tree.json
        let (spec, result) = DotWidgetValidator.validate(json: Data(json.utf8))
        return RenderResult(spec: result.isValid ? spec : nil, json: result.isValid ? json : nil,
                            issues: result.issues, warnings: warnings, error: nil)
    }

    /// Runs a tap or tick action and returns the new state.
    public func action(_ input: WidgetInput, name: String, args: String? = nil) async throws -> JSONValue {
        try await callAsync("__dotwidget.action()", input: input, extra: ["action": .string(name), "args": .string(args ?? "{}")])
    }

    /// Runs load(), which may fetch; returns the new state.
    public func load(_ input: WidgetInput) async throws -> JSONValue {
        box.fetches = 0
        box.params = input.params
        return try await callAsync("__dotwidget.load()", input: input, extra: [:], wait: 15)
    }

    /// Moments when the widget wants to be drawn again.
    public func timeline(_ input: WidgetInput) throws -> [Date] {
        let raw = try call("__dotwidget.timeline()", input: input)
        guard case .array(let times)? = JSONValue.parse(raw)?["times"] else { return [] }
        return times.compactMap { $0.doubleValue.map { Date(timeIntervalSince1970: $0 / 1000) } }
    }

    // MARK: Calls

    private func encode(_ i: WidgetInput, extra: [String: JSONValue] = [:]) -> String {
        var o: [String: JSONValue] = [
            "size": .string(i.size.rawValue), "now": .number((i.now.timeIntervalSince1970 * 1000).rounded()),
            "zone": .string(i.zone.identifier), "lang": .string(i.lang), "locale": .string(i.locale),
            "dark": .bool(i.dark), "fontScale": .number(i.fontScale), "platform": .string(i.platform),
            "inApp": .bool(i.inApp), "params": .object(i.params),
        ]
        if let s = i.state { o["state"] = s }
        let enc = JSONEncoder()
        func value<T: Encodable>(_ v: T) -> JSONValue? { (try? enc.encode(v)).flatMap { try? JSONDecoder().decode(JSONValue.self, from: $0) } }
        o["system"] = value(i.system.only(info.uses)) ?? .object([:])
        if info.declares("weather"), let w = i.weather { o["weather"] = value(w) }
        if info.declares("quote"), let q = i.quote { o["quote"] = value(q) }
        if let e = i.loadError { o["loadError"] = .string(e) }
        for (k, v) in extra { o[k] = v }
        return JSONValue.object(o).json
    }

    private func call(_ expr: String, input: WidgetInput) throws -> String {
        let payload = encode(input)
        var out: String?
        var err: String?
        let done = DispatchSemaphore(value: 0)
        queue.async { [box, context] in
            box!.input = payload
            box!.error = nil
            let v = context.evaluateScript(expr)
            if let e = box!.error { err = e } else { out = v?.toString() }
            done.signal()
        }
        if done.wait(timeout: .now() + timeout) == .timedOut { throw WidgetScriptError("The widget ran for more than \(Int(timeout * 1000)) ms.") }
        if let err { throw WidgetScriptError(err) }
        guard let out, out != "undefined" else { throw WidgetScriptError("The widget returned nothing.") }
        return out
    }

    private func callAsync(_ expr: String, input: WidgetInput, extra: [String: JSONValue], wait: TimeInterval? = nil) async throws -> JSONValue {
        let payload = encode(input, extra: extra)
        let limit = wait ?? timeout
        let raw: String = try await withCheckedThrowingContinuation { (cont: CheckedContinuation<String, Error>) in
            let once = Once(cont)
            queue.async { [box, context] in
                box!.input = payload
                box!.error = nil
                let ok: @convention(block) (String) -> Void = { s in once.resume(.success(s)) }
                let fail: @convention(block) (JSValue) -> Void = { e in once.resume(.failure(WidgetScriptError(e.toString() ?? "The action failed."))) }
                let promise = context.evaluateScript(expr)
                if let e = box!.error { once.resume(.failure(WidgetScriptError(e))); return }
                promise?.invokeMethod("then", withArguments: [unsafeBitCast(ok, to: AnyObject.self), unsafeBitCast(fail, to: AnyObject.self)])
            }
            DispatchQueue.global().asyncAfter(deadline: .now() + limit) {
                once.resume(.failure(WidgetScriptError("The widget ran for more than \(Int(limit * 1000)) ms.")))
            }
        }
        guard case .object(let obj)? = JSONValue.parse(raw) else { throw WidgetScriptError("The widget returned nothing.") }
        return obj["state"] ?? .object([:])
    }

    private final class Once: @unchecked Sendable {
        private var cont: CheckedContinuation<String, Error>?
        private let lock = NSLock()
        init(_ c: CheckedContinuation<String, Error>) { cont = c }
        func resume(_ r: Result<String, Error>) {
            lock.lock(); let c = cont; cont = nil; lock.unlock()
            c?.resume(with: r)
        }
    }

    private static func warnings(_ v: JSONValue?) -> [ScriptWarning] {
        guard case .array(let list)? = v else { return [] }
        return list.compactMap { w in
            guard let p = w["path"]?.stringValue, let m = w["message"]?.stringValue else { return nil }
            return ScriptWarning(path: p, message: m)
        }
    }

    static func quote(_ s: String) -> String { JSONValue.string(s).json }

    /// Date parts in a zone, the way the runtime's __host.dateParts wants them.
    public static func dateParts(_ ms: Double, _ zone: String) -> String {
        let tz = TimeZone(identifier: zone) ?? .current
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = tz
        let date = Date(timeIntervalSince1970: ms / 1000)
        let c = cal.dateComponents([.year, .month, .day, .hour, .minute, .second, .weekday], from: date)
        let weekday = ((c.weekday ?? 1) + 5) % 7 + 1 // Calendar: 1 = Sunday; DotWidget: 1 = Monday
        let offset = tz.secondsFromGMT(for: date) / 60
        return "{\"year\":\(c.year ?? 1970),\"month\":\(c.month ?? 1),\"day\":\(c.day ?? 1),\"hour\":\(c.hour ?? 0),\"minute\":\(c.minute ?? 0),\"second\":\(c.second ?? 0),\"weekday\":\(weekday),\"offset\":\(offset)}"
    }
}

/// Converts old DotWidget JSON widgets to JavaScript with js/legacy.js.
public enum LegacyWidgets {
    public static func toJS(_ specJSON: String, name: String) throws -> (source: String, notes: [String]) {
        guard let ctx = JSContext() else { throw WidgetScriptError("JavaScriptCore is not available.") }
        var failure: String?
        ctx.exceptionHandler = { _, ex in failure = ex?.toString() }
        ctx.evaluateScript(RuntimeScripts.legacy)
        ctx.setObject(specJSON, forKeyedSubscript: "__spec" as NSString)
        ctx.setObject(name, forKeyedSubscript: "__name" as NSString)
        let raw = ctx.evaluateScript("JSON.stringify(__legacy.toJs(__spec, { name: __name }))")?.toString()
        if let failure { throw WidgetScriptError(failure) }
        guard let raw, let v = JSONValue.parse(raw), let source = v["source"]?.stringValue else {
            throw WidgetScriptError("The converter returned nothing.")
        }
        var notes: [String] = []
        if case .array(let list)? = v["notes"] { notes = list.compactMap { $0.stringValue } }
        return (source, notes)
    }
}
#endif
