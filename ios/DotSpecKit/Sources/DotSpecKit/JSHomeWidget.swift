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

    public func state(for id: String) -> JSONValue? {
        defaults.string(forKey: "dotspec.state.\(id)").flatMap(JSONValue.parse)
    }

    public func save(_ state: JSONValue, for id: String) {
        let json = state.json
        guard json.utf8.count <= 65_536 else { return }
        defaults.set(json, forKey: "dotspec.state.\(id)")
    }

    public func forget(_ id: String) { defaults.removeObject(forKey: "dotspec.state.\(id)") }
}

/// Builds WidgetKit timelines for a JavaScript widget. JavaScript runs here, while the timeline
/// is built; the entries hold plain trees that SwiftUI draws.
public enum JSHomeWidget {
    public struct Entry: Sendable {
        public let date: Date
        public let spec: DotSpec?
        public let problem: String?
    }

    /// Draws the widget at each moment it needs: every minute for an hour when its tree shows the
    /// time, else every 15 minutes, plus any moments its timeline() asks for. At most 60 entries.
    public static func entries(source: String, size: WidgetSize, params: [String: JSONValue] = [:],
                               state: JSONValue? = nil, system: SystemInfo, weather: WidgetWeather? = nil,
                               quote: WidgetQuote? = nil, dark: Bool = false, from start: Date = Date()) -> [Entry] {
        let session: JSWidgetSession
        do { session = try JSWidgetSession(source: source) } catch {
            return [Entry(date: start, spec: nil, problem: "\(error)")]
        }
        func input(_ at: Date) -> WidgetInput {
            WidgetInput(size: size, now: at, dark: dark, params: params, state: state ?? session.info.initialState,
                        system: system, weather: weather, quote: quote)
        }
        let first = session.render(input(start))
        guard let spec = first.spec else { return [Entry(date: start, spec: nil, problem: first.problems().first)] }
        var dates = DotSpecTimeline.entryDates(for: spec, from: start)
        if let extra = try? session.timeline(input(start)) { dates.append(contentsOf: extra) }
        dates = Array(Set(dates)).sorted().prefix(60).map { $0 }
        return dates.map { date in
            if date == dates.first { return Entry(date: date, spec: spec, problem: nil) }
            let r = session.render(input(date))
            return Entry(date: date, spec: r.spec ?? spec, problem: nil)
        }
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
