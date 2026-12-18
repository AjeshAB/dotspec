import SwiftUI
import DotSpecKit

@main
struct DotSpecDemoApp: App {
    var body: some Scene {
        WindowGroup { GalleryView() }
    }
}

/// Every bundled sample, drawn with DotSpecView at its real widget size.
struct GalleryView: View {
    private let entries = SpecCatalog.bundled(folder: "samples")

    var body: some View {
        NavigationStack {
            TimelineView(.everyMinute) { context in
                let device = DeviceSnapshot.current(at: context.date, weather: .demo, quote: .demo)
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 24) {
                        Text("Add the DotSpec widget to your Home Screen, then long-press it and choose Edit Widget to pick a design.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                        ForEach(entries) { entry in
                            VStack(alignment: .leading, spacing: 8) {
                                Text(entry.title).font(.headline)
                                DotSpecView(spec: entry.spec, device: device, drawsBackground: true)
                                    .frame(width: width(entry.spec.size), height: height(entry.spec.size))
                                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                            }
                        }
                    }
                    .padding()
                }
            }
            .navigationTitle("DotSpec")
        }
    }

    // Roughly the iPhone 15 widget sizes in points.
    private func width(_ size: WidgetSize) -> CGFloat { size == .small ? 170 : 364 }
    private func height(_ size: WidgetSize) -> CGFloat { size == .large ? 382 : 170 }
}
