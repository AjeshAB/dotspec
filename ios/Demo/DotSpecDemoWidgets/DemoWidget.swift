import AppIntents
import SwiftUI
import WidgetKit
import DotSpecKit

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

    init(_ entry: CatalogEntry) {
        id = entry.id
        title = entry.title
        size = entry.spec.size.rawValue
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
    static let all = SpecCatalog.bundled(folder: "samples")
}

struct PickDesign: WidgetConfigurationIntent {
    static var title: LocalizedStringResource = "Pick a design"
    static var description = IntentDescription("Choose which DotSpec sample this widget shows.")

    @Parameter(title: "Design")
    var design: SampleEntity?
}

struct DemoEntry: TimelineEntry {
    let date: Date
    let spec: DotSpec?
    let device: DeviceSnapshot
}

struct DemoProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> DemoEntry {
        entry(for: nil, family: context.family, at: .now, battery: nil)
    }

    func snapshot(for configuration: PickDesign, in context: Context) async -> DemoEntry {
        let battery = await Self.battery()
        return entry(for: configuration.design?.id, family: context.family, at: .now, battery: battery)
    }

    func timeline(for configuration: PickDesign, in context: Context) async -> Timeline<DemoEntry> {
        let id = configuration.design?.id
        let spec = spec(for: id, family: context.family)
        let battery = await Self.battery()
        let entries = DotSpecTimeline.entryDates(for: spec).map { date in
            entry(for: id, family: context.family, at: date, battery: battery)
        }
        return Timeline(entries: entries, policy: .atEnd)
    }

    /// Battery level and charging state, read once per timeline.
    private static func battery() async -> (level: Int?, charging: Bool) {
        await MainActor.run {
            let now = DeviceSnapshot.current()
            return (now.batteryLevel, now.charging)
        }
    }

    /// The chosen sample, or the first sample of this widget's size when none is chosen.
    private func spec(for id: String?, family: WidgetFamily) -> DotSpec? {
        if let id, let chosen = Samples.all.first(where: { $0.id == id }) { return chosen.spec }
        return Samples.all.first(where: { $0.spec.size == WidgetSize(family) })?.spec
    }

    private func entry(for id: String?, family: WidgetFamily, at date: Date, battery: (level: Int?, charging: Bool)?) -> DemoEntry {
        // The demo has no weather service, so it shows fixed sample values.
        let device = DeviceSnapshot(
            now: date, zone: .current,
            batteryLevel: battery?.level, charging: battery?.charging ?? false,
            weather: .demo, quote: .demo
        )
        return DemoEntry(date: date, spec: spec(for: id, family: family), device: device)
    }
}

struct DemoWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "DotSpecDemo", intent: PickDesign.self, provider: DemoProvider()) { entry in
            DotSpecWidgetView(spec: entry.spec, device: entry.device)
        }
        .configurationDisplayName("DotSpec")
        .description("A sample DotSpec design. Edit the widget to pick another.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

@main
struct DemoWidgets: WidgetBundle {
    var body: some Widget { DemoWidget() }
}
