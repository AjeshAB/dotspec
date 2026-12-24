import Foundation

/// How a widget works in one place: inside the host app, or on the home screen.
public enum SupportLevel: String, Codable, Sendable {
    /// Works as designed.
    case live
    /// A game that moves one step per tap instead of in real time.
    case turns
}

/// What one platform can do with a widget. full is false when some part of it does nothing there.
public struct PlatformSupport: Codable, Sendable, Equatable {
    public var full: Bool
    public var app: SupportLevel
    public var home: SupportLevel
    public var notes: [String]
}

/// Where a widget works. Hosts show it as badges and filter on it. Copy of Support.kt: the same
/// levels and the same notes.
public struct Support: Codable, Sendable, Equatable {
    public var android: PlatformSupport
    public var ios: PlatformSupport

    /// From a drawn tree alone.
    public static func of(_ spec: DotWidgetSpec) -> Support { of(nil, [spec]) }

    /// From a widget's own description and one or more of its drawn trees. A widget that ticks in
    /// the app moves one step per tap on home screens; Android-only phone data leaves it
    /// part-working on iPhone.
    public static func of(_ info: WidgetInfo?, _ trees: [DotWidgetSpec]) -> Support {
        var taps: [(TapAction, Bool)] = [] // action, on a container (not the widget)
        for spec in trees {
            if let t = spec.tap { taps.append((t, false)) }
            spec.root.walk { node, _ in
                if let t = node.container?.tap { taps.append((t, true)) }
            }
        }
        let ticks = (info?.tick ?? 0) > 0
        let home: SupportLevel = ticks ? .turns : .live
        var aNotes: [String] = [], iNotes: [String] = []
        var aFull = true, iFull = true
        if ticks {
            aNotes.append("Home screen game moves one step per tap")
            iNotes.append("Home screen game moves one step per tap")
        }
        for (t, _) in taps where t.kind == .app {
            if t.android == nil { aFull = false; aNotes.append("Opens an app only on iPhone") }
            if t.ios == nil { iFull = false; iNotes.append("Opens an app only on Android") }
        }
        if taps.contains(where: { $0.0.kind == .action }) { iNotes.append("Buttons on the home screen need iOS 17 or later") }
        if trees.contains(where: { $0.size == .small }) && taps.contains(where: { $0.1 }) {
            iNotes.append("Small iPhone widgets use one tap action for the whole widget")
        }
        let androidOnly = (info?.uses ?? []).filter { SystemInfo.androidOnly.contains($0) }
        if !androidOnly.isEmpty {
            iFull = false
            iNotes.append("No \(androidOnly.map(label).joined(separator: ", ")) on iPhone")
        }
        func distinct(_ a: [String]) -> [String] {
            var seen = Set<String>()
            return a.filter { seen.insert($0).inserted }
        }
        return Support(
            android: PlatformSupport(full: aFull, app: .live, home: home, notes: distinct(aNotes)),
            ios: PlatformSupport(full: iFull, app: .live, home: home, notes: distinct(iNotes))
        )
    }

    private static func label(_ capability: String) -> String {
        switch capability {
        case "audio": return "ringer mode"
        case "alarm": return "next alarm"
        case "dnd": return "Do Not Disturb"
        default: return capability
        }
    }
}
