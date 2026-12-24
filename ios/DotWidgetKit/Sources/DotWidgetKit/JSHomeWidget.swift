#if canImport(JavaScriptCore)
import Foundation

/// One JavaScript widget file: a bundled sample or one your app saved.
public struct JSWidgetFile: Identifiable, Sendable {
    public let id: String
    public let title: String
    public let source: String
    /// The size in the file name ("07-small-neon-time.js"), when it has one.
    public let size: WidgetSize?
}

/// Loads .js widget files from a folder. Nothing runs until a file is drawn.
public enum JSWidgetCatalog {
    public static func bundled(folder: String, bundle: Bundle = .main, idPrefix: String = "") -> [JSWidgetFile] {
        guard let dir = bundle.url(forResource: folder, withExtension: nil) else { return [] }
        return load(directory: dir, idPrefix: idPrefix)
    }

    public static func load(directory: URL, idPrefix: String = "") -> [JSWidgetFile] {
        let files = (try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)) ?? []
        return files
            .filter { $0.pathExtension == "js" }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
            .compactMap { file in
                guard let source = try? String(contentsOf: file, encoding: .utf8) else { return nil }
                let stem = file.deletingPathExtension().lastPathComponent
                let size = WidgetSize.allCases.first { stem.contains("-\($0.rawValue)-") }
                return JSWidgetFile(id: idPrefix + stem, title: SpecCatalog.title(stem), source: source, size: size)
            }
    }
}

/// Widget state kept between timeline reloads and button presses, in an App Group's defaults so
/// the app and its widget extension share it.
public struct JSWidgetStateStore: Sendable {
    private let suite: String?
    public init(appGroup: String? = nil) { suite = appGroup }

    private var defaults: UserDefaults { suite.flatMap(UserDefaults.init(suiteName:)) ?? .standard }

    // Before 0.2.0 the engine was called DotSpec and kept these under "dotspec." keys. Reads fall
    // back to them, so widgets placed before the rename keep their state.
    private static let oldPrefix = "dotspec."

    private func string(_ key: String, _ id: String) -> String? {
        defaults.string(forKey: "dotwidget.\(key).\(id)") ?? defaults.string(forKey: "\(Self.oldPrefix)\(key).\(id)")
    }

    public func state(for id: String) -> JSONValue? {
        string("state", id).flatMap(JSONValue.parse)
    }

    public func save(_ state: JSONValue, for id: String) {
        let json = state.json
        guard json.utf8.count <= 65_536 else { return }
        defaults.set(json, forKey: "dotwidget.state.\(id)")
        defaults.removeObject(forKey: "\(Self.oldPrefix)state.\(id)")
    }

    public func forget(_ id: String) {
        for prefix in ["dotwidget.", Self.oldPrefix] {
            defaults.removeObject(forKey: "\(prefix)state.\(id)")
            defaults.removeObject(forKey: "\(prefix)loaded.\(id)")
            defaults.removeObject(forKey: "\(prefix)loadError.\(id)")
        }
    }

    /// When load() last ran for this widget, or nil.
    public func lastLoad(for id: String) -> Date? {
        let t = defaults.double(forKey: "dotwidget.loaded.\(id)")
        let old = defaults.double(forKey: "\(Self.oldPrefix)loaded.\(id)")
        let at = t > 0 ? t : old
        return at > 0 ? Date(timeIntervalSince1970: at) : nil
    }

    /// Why the last load() failed (a script error, not an API error, which the widget sees itself).
    public func loadError(for id: String) -> String? {
        defaults.object(forKey: "dotwidget.loaded.\(id)") != nil
            ? defaults.string(forKey: "dotwidget.loadError.\(id)")
            : defaults.string(forKey: "\(Self.oldPrefix)loadError.\(id)")
    }

    func markLoaded(_ id: String, at: Date, error: String?) {
        defaults.set(at.timeIntervalSince1970, forKey: "dotwidget.loaded.\(id)")
        defaults.set(error, forKey: "dotwidget.loadError.\(id)")
    }
}

/// Builds WidgetKit timelines for a JavaScript widget. JavaScript runs here, while the timeline
/// is built; the entries hold plain trees that SwiftUI draws.
public enum JSHomeWidget {
    public struct Entry: Sendable {
        public let date: Date
        public let spec: DotWidgetSpec?
        public let problem: String?
    }

    /// Draws the widget at each moment it needs: every minute for an hour when its tree shows the
    /// time, else every 15 minutes, plus any moments its timeline() asks for. At most 60 entries.
    public static func entries(source: String, size: WidgetSize, params: [String: JSONValue] = [:],
                               state: JSONValue? = nil, system: SystemInfo, weather: WidgetWeather? = nil,
                               quote: WidgetQuote? = nil, dark: Bool = false, loadError: String? = nil,
                               from start: Date = Date()) -> [Entry] {
        let session: JSWidgetSession
        do { session = try JSWidgetSession(source: source) } catch {
            return [Entry(date: start, spec: nil, problem: "\(error)")]
        }
        func input(_ at: Date) -> WidgetInput {
            WidgetInput(size: size, now: at, dark: dark, params: params, state: state ?? session.info.initialState,
                        system: system, weather: weather, quote: quote, loadError: loadError)
        }
        let first = session.render(input(start))
        guard let spec = first.spec else { return [Entry(date: start, spec: nil, problem: first.problems().first)] }
        var dates = DotWidgetTimeline.entryDates(for: spec, from: start)
        if let extra = try? session.timeline(input(start)) { dates.append(contentsOf: extra) }
        dates = Array(Set(dates)).sorted().prefix(60).map { $0 }
        return dates.map { date in
            if date == dates.first { return Entry(date: date, spec: spec, problem: nil) }
            let r = session.render(input(date))
            return Entry(date: date, spec: r.spec ?? spec, problem: nil)
        }
    }

    /// Runs load() when the widget has one (or an api) and `refresh` minutes have passed since it
    /// last ran, and saves the new state. Call it from the timeline provider before `entries`, so
    /// widgets that fetch stay fresh on the home screen. Returns true when load() ran.
    @discardableResult
    public static func refreshIfDue(source: String, id: String, size: WidgetSize, params: [String: JSONValue] = [:],
                                    store: JSWidgetStateStore, system: SystemInfo, host: WidgetHost = URLSessionWidgetHost(),
                                    now: Date = Date()) async -> Bool {
        guard let session = try? JSWidgetSession(source: source, host: host), session.info.hasLoad, session.info.refresh > 0 else { return false }
        if let last = store.lastLoad(for: id), now.timeIntervalSince(last) < Double(session.info.refresh) * 60 - 30 { return false }
        let input = WidgetInput(size: size, now: now, params: params, state: store.state(for: id) ?? session.info.initialState,
                                system: system, loadError: store.loadError(for: id))
        do {
            let state = try await session.load(input)
            store.save(state, for: id)
            store.markLoaded(id, at: now, error: nil)
        } catch {
            store.markLoaded(id, at: now, error: String("\(error)".prefix(200)))
        }
        return true
    }

    /// When WidgetKit should ask for a new timeline: after the widget's `refresh` minutes, so
    /// load() can run again; nil when it doesn't load.
    public static func nextRefresh(source: String, after now: Date = Date()) -> Date? {
        guard let info = try? JSWidgetSession(source: source).info, info.hasLoad, info.refresh > 0 else { return nil }
        return now.addingTimeInterval(Double(info.refresh) * 60)
    }

    /// Runs an action from a home-screen button and saves the new state.
    public static func run(source: String, id: String, size: WidgetSize, name: String, args: String?,
                           params: [String: JSONValue] = [:], store: JSWidgetStateStore, system: SystemInfo) async throws {
        let session = try JSWidgetSession(source: source)
        let input = WidgetInput(size: size, params: params, state: store.state(for: id) ?? session.info.initialState, system: system)
        let state = try await session.action(input, name: name, args: args)
        store.save(state, for: id)
    }
}
#endif
