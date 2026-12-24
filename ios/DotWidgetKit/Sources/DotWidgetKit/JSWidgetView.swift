#if canImport(SwiftUI) && canImport(JavaScriptCore)
import SwiftUI

/// Runs a JavaScript widget live inside an app: draws it, runs its actions when a box is tapped,
/// and ticks it while it is on screen. Home screens draw cached trees instead (see the README).
@MainActor
public final class JSWidgetModel: ObservableObject {
    @Published public private(set) var spec: DotWidgetSpec?
    @Published public private(set) var problems: [String] = []
    @Published public var state: JSONValue?

    public let session: JSWidgetSession?
    public var size: WidgetSize { didSet { redraw() } }
    public var params: [String: JSONValue] { didSet { redraw() } }
    public var dark: Bool { didSet { redraw() } }
    public var system: SystemInfo
    public var weather: WidgetWeather?
    public var quote: WidgetQuote?
    private var ticker: Task<Void, Never>?
    private var busy = false

    public init(source: String, size: WidgetSize, params: [String: JSONValue] = [:], dark: Bool = false,
                system: SystemInfo = IOSSystemInfo.current(), host: WidgetHost = NoWidgetHost()) {
        self.size = size; self.params = params; self.dark = dark; self.system = system
        do {
            let s = try JSWidgetSession(source: source, host: host)
            session = s
            state = s.info.initialState
        } catch {
            session = nil
            problems = ["\(error)"]
        }
        redraw()
    }

    func input() -> WidgetInput {
        WidgetInput(size: size, dark: dark, inApp: true, params: params, state: state, system: system,
                    weather: weather, quote: quote)
    }

    public func redraw() {
        guard let session else { return }
        let r = session.render(input())
        spec = r.spec
        problems = r.problems()
    }

    /// Runs one of the widget's actions, then draws again.
    public func run(_ name: String, args: String? = nil) {
        guard let session, !busy else { return }
        busy = true
        let i = input()
        Task {
            defer { busy = false }
            do {
                state = try await session.action(i, name: name, args: args)
                redraw()
            } catch {
                problems = ["\(error)"]
            }
        }
    }

    /// Runs load() once (network data for widgets with hosts).
    public func load() async {
        guard let session, session.info.hasLoad else { return }
        do { state = try await session.load(input()); redraw() } catch { problems = ["\(error)"] }
    }

    public func startTicking() {
        guard let session, session.info.tick > 0, ticker == nil else { return }
        let ms = UInt64(max(session.info.tick, 100))
        ticker = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: ms * 1_000_000)
                self?.run("tick")
            }
        }
    }

    public func stopTicking() { ticker?.cancel(); ticker = nil }
}

/// The live in-app view of a JavaScript widget.
public struct JSWidgetView: View {
    @ObservedObject var model: JSWidgetModel
    let onOtherTap: ((TapAction) -> Void)?

    public init(model: JSWidgetModel, onOtherTap: ((TapAction) -> Void)? = nil) {
        self.model = model
        self.onOtherTap = onOtherTap
    }

    public var body: some View {
        Group {
            if let spec = model.spec {
                DotWidgetView(spec: spec, device: DeviceSnapshot(now: Date()), drawsBackground: true, interactive: true,
                            onTap: { tap in
                                if tap.kind == .action, let name = tap.name { model.run(name, args: tap.args) }
                                else { onOtherTap?(tap) }
                            })
            } else {
                Text(model.problems.first ?? "Nothing to show")
                    .font(.footnote).foregroundStyle(.secondary).padding()
            }
        }
        .onAppear { model.startTicking() }
        .onDisappear { model.stopTicking() }
        .task { await model.load() }
    }
}
#endif
