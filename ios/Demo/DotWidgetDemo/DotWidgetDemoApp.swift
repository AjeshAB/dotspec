import SwiftUI
import DotWidgetKit

@main
struct DotWidgetDemoApp: App {
    var body: some Scene {
        WindowGroup { GalleryView() }
    }
}

/// Every bundled JavaScript sample, running live at its real widget size: buttons work and games
/// tick while they are on screen.
struct GalleryView: View {
    private let files = JSWidgetCatalog.bundled(folder: "samples")

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 24) {
                    Text("Add the DotWidget widget to your Home Screen, then long-press it and choose Edit Widget to pick a design.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                    ForEach(files) { file in
                        VStack(alignment: .leading, spacing: 8) {
                            Text(file.title).font(.headline)
                            LiveSample(file: file)
                        }
                    }
                }
                .padding()
            }
            .navigationTitle("DotWidget")
        }
    }
}

/// One sample with its own JavaScript context, made when it scrolls into view.
struct LiveSample: View {
    let file: JSWidgetFile
    @StateObject private var model: JSWidgetModel

    init(file: JSWidgetFile) {
        self.file = file
        _model = StateObject(wrappedValue: JSWidgetModel(source: file.source, size: file.size ?? .small))
    }

    var body: some View {
        let size = file.size ?? .small
        JSWidgetView(model: model)
            .frame(width: size == .small ? 170 : 364, height: size == .large ? 382 : 170)
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}
