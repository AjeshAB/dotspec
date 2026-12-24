import AppIntents
import SwiftUI
import WidgetKit
import DotWidgetKit

/// A bundled sample the user can pick in Edit Widget.
struct SampleEntity: AppEntity {
    static var typeDisplayRepresentation: TypeDisplayRepresentation = "Design"
    static var defaultQuery = SampleQuery()

    let id: String
    let title: String
    let size: String

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(title)", subtitle: "\(size.capitalized)")
    }

    init(_ file: JSWidgetFile) {
        id = file.id
        title = file.title
        size = file.size?.rawValue ?? "small"
    }
}

struct SampleQuery: EntityQuery {
    func entities(for identifiers: [String]) async throws -> [SampleEntity] {
        Samples.all.filter { identifiers.contains($0.id) }.map(SampleEntity.init)
    }

    func suggestedEntities() async throws -> [SampleEntity] {
        Samples.all.map(SampleEntity.init)
    }
}

enum Samples {
    static let all = JSWidgetCatalog.bundled(folder: "samples")
    static let store = JSWidgetStateStore()

    /// The chosen sample, or the first sample of this widget's size when none is chosen.
    static func file(_ id: String?, family: WidgetFamily) -> JSWidgetFile? {
        if let id, let chosen = all.first(where: { $0.id == id }) { return chosen }
        return all.first(where: { $0.size == WidgetSize(family) })
    }
}

struct PickDesign: WidgetConfigurationIntent {
    static var title: LocalizedStringResource = "Pick a design"
    static var description = IntentDescription("Choose which DotWidget sample this widget shows.")

    @Parameter(title: "Design")
    var design: SampleEntity?
}

/// A button on the home screen: runs the widget's JavaScript action, saves its state, redraws.
struct RunWidgetAction: AppIntent {
    static var title: LocalizedStringResource = "Run widget action"
    static var isDiscoverable = false

    @Parameter(title: "Widget") var widget: String
    @Parameter(title: "Size") var size: String
    @Parameter(title: "Action") var name: String
    @Parameter(title: "Arguments") var args: String

    init() {}
    init(widget: String, size: WidgetSize, name: String, args: String?) {
        self.widget = widget; self.size = size.rawValue; self.name = name; self.args = args ?? "{}"
    }

    func perform() async throws -> some IntentResult {
        guard let file = Samples.all.first(where: { $0.id == widget }) else { return .result() }
        try await JSHomeWidget.run(source: file.source, id: "\(widget)-\(size)", size: WidgetSize(rawValue: size) ?? .small,
                                   name: name, args: args, store: Samples.store, system: IOSSystemInfo.current())
        return .result()
    }
}

struct DemoEntry: TimelineEntry {
    let date: Date
    let id: String?
    let spec: DotWidgetSpec?
    let problem: String?
}

struct DemoProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> DemoEntry {
        DemoEntry(date: .now, id: nil, spec: nil, problem: nil)
    }

    func snapshot(for configuration: PickDesign, in context: Context) async -> DemoEntry {
        entries(configuration, context.family).first ?? placeholder(in: context)
    }

    func timeline(for configuration: PickDesign, in context: Context) async -> Timeline<DemoEntry> {
        // Widgets that fetch (load or api) refresh here, then ask for a new timeline when due.
        if let file = Samples.file(configuration.design?.id, family: context.family) {
            let size = WidgetSize(context.family)
            await JSHomeWidget.refreshIfDue(source: file.source, id: "\(file.id)-\(size.rawValue)", size: size,
                                            store: Samples.store, system: IOSSystemInfo.current())
            if let next = JSHomeWidget.nextRefresh(source: file.source) {
                return Timeline(entries: entries(configuration, context.family), policy: .after(next))
            }
        }
        return Timeline(entries: entries(configuration, context.family), policy: .atEnd)
    }

    private func entries(_ configuration: PickDesign, _ family: WidgetFamily) -> [DemoEntry] {
        guard let file = Samples.file(configuration.design?.id, family: family) else { return [] }
        let size = WidgetSize(family)
        // The demo has no weather service, so it shows fixed sample values.
        return JSHomeWidget.entries(
            source: file.source, size: size, state: Samples.store.state(for: "\(file.id)-\(size.rawValue)"),
            system: IOSSystemInfo.current(),
            weather: WidgetWeather(temp: 29, high: 31, low: 24, condition: "Light rain", icon: "rain", place: "Kochi"),
            quote: WidgetQuote(text: "Small steps every day add up.", author: "DotWidget")
        ).map { DemoEntry(date: $0.date, id: file.id, spec: $0.spec, problem: $0.problem) }
    }
}

struct DemoWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "DotWidgetDemo", intent: PickDesign.self, provider: DemoProvider()) { entry in
            DemoWidgetView(entry: entry)
        }
        .configurationDisplayName("DotWidget")
        .description("A sample DotWidget design. Edit the widget to pick another.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

struct DemoWidgetView: View {
    let entry: DemoEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        if let spec = entry.spec, let id = entry.id {
            let size = WidgetSize(family)
            DotWidgetView(spec: spec, device: DeviceSnapshot(now: entry.date), actionButton: { tap, label in
                AnyView(Button(intent: RunWidgetAction(widget: id, size: size, name: tap.name ?? "", args: tap.args)) { label }
                    .buttonStyle(.plain))
            })
            .containerBackground(for: .widget) { Color(dot: spec.theme.bg, spec.theme) }
        } else {
            Text(entry.problem ?? "Choose a design")
                .font(.caption).foregroundStyle(.secondary).padding()
                .containerBackground(for: .widget) { Color.gray.opacity(0.15) }
        }
    }
}

@main
struct DemoWidgets: WidgetBundle {
    var body: some Widget { DemoWidget() }
}
