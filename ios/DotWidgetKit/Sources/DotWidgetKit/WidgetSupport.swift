import Foundation

/// When a widget showing this spec should get new timeline entries. Clock and minute
/// bindings need one entry per minute; everything else (dates, countdowns, battery, cached
/// network data) is fine every 15 minutes. Each entry resolves its bindings at its own date.
public enum DotWidgetTimeline {
    public static func entryDates(for spec: DotWidgetSpec?, from start: Date = .now, calendar: Calendar = .current) -> [Date] {
        let first = calendar.dateInterval(of: .minute, for: start)?.start ?? start
        let everyMinute = spec.map { !Bindings.volatilities($0).isDisjoint(with: [.clock, .minute]) } ?? false
        let step: TimeInterval = everyMinute ? 60 : 15 * 60
        let count = everyMinute ? 60 : 4
        return (0..<count).map { first.addingTimeInterval(Double($0) * step) }
    }
}

#if canImport(WidgetKit) && canImport(SwiftUI)
import SwiftUI
import WidgetKit

public extension WidgetSize {
    /// The DotWidget size that fits a WidgetKit family.
    init(_ family: WidgetFamily) {
        switch family {
        case .systemMedium: self = .medium
        case .systemLarge, .systemExtraLarge: self = .large
        default: self = .small
        }
    }
}

/// A complete widget body: draws the spec and its theme background with
/// `containerBackground`, or a short message when the spec is missing or the wrong size.
/// Use it with `.contentMarginsDisabled()` on your widget configuration.
@available(iOS 17.0, macOS 14.0, *)
public struct DotWidgetHomeView: View {
    let spec: DotWidgetSpec?
    let device: DeviceSnapshot
    let emptyMessage: String
    let images: (String) -> Image?
    @Environment(\.widgetFamily) private var family

    /// `images` supplies the picture for each image node's src key (load it in your timeline
    /// provider); nil shows a muted placeholder.
    public init(
        spec: DotWidgetSpec?, device: DeviceSnapshot, emptyMessage: String = "Choose a design",
        images: @escaping (String) -> Image? = { _ in nil }
    ) {
        self.spec = spec
        self.device = device
        self.emptyMessage = emptyMessage
        self.images = images
    }

    public var body: some View {
        if let spec, spec.size == WidgetSize(family) {
            DotWidgetView(spec: spec, device: device, images: images)
                .containerBackground(for: .widget) { Color(dot: spec.theme.bg, spec.theme) }
        } else {
            VStack(spacing: 6) {
                Image(systemName: "square.dashed").font(.title2)
                Text(spec.map { "This design is for a \($0.size.rawValue) widget" } ?? emptyMessage)
                    .font(.caption)
                    .multilineTextAlignment(.center)
            }
            .foregroundStyle(.secondary)
            .padding()
            .containerBackground(for: .widget) { Color.gray.opacity(0.15) }
        }
    }
}
#endif

#if canImport(UIKit) && os(iOS)
import UIKit

public extension DeviceSnapshot {
    /// A snapshot of this iPhone or iPad at `date`: battery from UIDevice, plus any weather
    /// and quote your app has cached. Widgets must not fetch from the network while rendering.
    @MainActor
    static func current(at date: Date = .now, weather: WeatherSnapshot? = nil, quote: QuoteSnapshot? = nil) -> DeviceSnapshot {
        let device = UIDevice.current
        device.isBatteryMonitoringEnabled = true
        let level = device.batteryLevel
        let state = device.batteryState
        return DeviceSnapshot(
            now: date,
            zone: .current,
            batteryLevel: level < 0 ? nil : Int((level * 100).rounded()),
            charging: state == .charging || state == .full,
            weather: weather,
            quote: quote
        )
    }
}
#endif
