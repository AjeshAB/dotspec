import Foundation

/// How a widget works in one place: inside the host app, or on the home screen.
public enum SupportLevel: String, Codable, Sendable {
    /// Works as designed.
    case live
    /// A game played one move per button tap instead of in real time.
    case turns
    /// A picture of an html page, taken by the host app; tapping opens the live page.
    case snapshot
}

/// What one platform can do with a widget. full is false when some part of it does nothing there.
public struct PlatformSupport: Codable, Sendable, Equatable {
    public var full: Bool
    public var app: SupportLevel
    public var home: SupportLevel
    public var notes: [String]
}

/// Where a widget works, worked out from its spec alone. Hosts show it as badges and filter on
/// it. Copy of Support.kt: the same levels and the same notes.
public struct Support: Codable, Sendable, Equatable {
    public var android: PlatformSupport
    public var ios: PlatformSupport

    public static func of(_ spec: DotSpec) -> Support {
        var game = false, html = false
        var taps: [(TapAction, Bool)] = [] // action, on a container (not the widget)
        if let t = spec.tap { taps.append((t, false)) }
        spec.root.walk { node, _ in
            if case .game = node { game = true }
            if case .html = node { html = true }
            if let t = node.container?.tap { taps.append((t, true)) }
        }
        let home: SupportLevel = html ? .snapshot : (game ? .turns : .live)
        var aNotes: [String] = [], iNotes: [String] = []
        var aFull = true, iFull = true
        if html {
            aNotes.append("Home screen shows a picture of the page")
            iNotes.append("Home screen shows a picture of the page")
        }
        if game {
            aNotes.append("Home screen game moves one step per tap")
            iNotes.append("Home screen game moves one step per tap (iOS 17 or later)")
        }
        for (t, _) in taps where t.kind == .app {
            if t.android == nil { aFull = false; aNotes.append("Opens an app only on iPhone") }
            if t.ios == nil { iFull = false; iNotes.append("Opens an app only on Android") }
        }
        if spec.size == .small && taps.contains(where: { $0.1 }) {
            iNotes.append("Small iPhone widgets use one tap action for the whole widget")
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
}
