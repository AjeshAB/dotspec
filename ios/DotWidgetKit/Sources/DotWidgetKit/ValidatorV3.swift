import Foundation

// v3 checks: tap actions. A port of checkTap in DotWidgetValidator.kt: same checks, same codes.

extension DotWidgetValidator {
    static let blockedSchemes: Set<String> = [
        "http", "https", "file", "ftp", "javascript", "data", "about", "blob", "content", "intent", "tel", "telprompt", "sms", "mailto",
        "facetime", "facetime-audio",
    ]
    private static let androidRe = try! NSRegularExpression(pattern: Limits.androidPackage)
    private static let iosRe = try! NSRegularExpression(pattern: Limits.iosScheme)
    private static let actionRe = try! NSRegularExpression(pattern: Limits.actionName)

    static func checkTap(_ spec: DotWidgetSpec, _ t: TapAction, _ path: String, _ issues: inout [Issue]) {
        func err(_ p: String, _ msg: String) { issues.append(Issue(path: p, code: "tap", message: msg, severity: .error)) }
        let sheetFields = t.text != nil || !t.rows.isEmpty
        let appFields = t.android != nil || t.ios != nil
        switch t.kind {
        case .sheet:
            if t.title == nil && t.text == nil && t.rows.isEmpty { err(path, "A sheet needs a title, text or rows.") }
            if appFields { err(path, "android and ios are only for do app.") }
        case .app:
            if !appFields { err(path, "do app needs an android package, an ios URL scheme, or both.") }
            if sheetFields { err(path, "text and rows are only for do sheet.") }
        case .action:
            if let n = t.name, matches(actionRe, n) {} else {
                err("\(path).name", "do action needs the name of one of the widget's actions: letters, digits and _.")
            }
            if let a = t.args {
                if a.utf16.count > Limits.actionArgsMax { err("\(path).args", "Action args are at most \(Limits.actionArgsMax) characters.") }
                let obj = a.data(using: .utf8).flatMap { try? JSONSerialization.jsonObject(with: $0) }
                if !(obj is [String: Any]) { err("\(path).args", "Action args are a JSON object, like {\"i\": 3}.") }
            }
            if t.title != nil || sheetFields || appFields { err(path, "do action takes only name and args.") }
        case .open, .none:
            if t.title != nil || sheetFields || appFields || t.name != nil || t.args != nil { err(path, "do \(t.kind.rawValue) takes no other fields.") }
        }
        if t.kind != .action && (t.name != nil || t.args != nil) { err(path, "name and args are only for do action.") }
        if let s = t.title {
            text(&issues, "\(path).title", s, Limits.sheetTitleMax)
            template(spec, "\(path).title", s, &issues)
        }
        if let s = t.text {
            text(&issues, "\(path).text", s, Limits.textMaxLen)
            template(spec, "\(path).text", s, &issues)
        }
        if t.rows.count > Limits.sheetMaxRows { err("\(path).rows", "At most \(Limits.sheetMaxRows) rows.") }
        for (i, row) in t.rows.enumerated() {
            for (field, v) in [("label", row.label), ("value", row.value)] {
                let p = "\(path).rows[\(i)].\(field)"
                text(&issues, p, v, Limits.sheetLabelMax)
                template(spec, p, v, &issues)
            }
        }
        if let a = t.android, !matches(androidRe, a) || a.utf16.count > 100 {
            err("\(path).android", "Use an Android package id like com.spotify.music.")
        }
        if let i = t.ios {
            if !matches(iosRe, i) {
                err("\(path).ios", "Use an iOS URL scheme name like spotify, without :// or a path.")
            } else if blockedSchemes.contains(i.lowercased()) {
                err("\(path).ios", "Taps open apps, not web pages, files, calls or messages.")
            }
        }
    }
}
