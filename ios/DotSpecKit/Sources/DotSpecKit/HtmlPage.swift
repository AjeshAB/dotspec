import Foundation

/// Builds the page a host loads for an `HtmlNode`, and reads what the page sends back. Copy of
/// HtmlPage.kt.
///
/// Load it in a WKWebView with JavaScript on and nothing else: no network (cancel every
/// navigation after the first load; the page's CSP also blocks it), no file access, no storage
/// (use a non-persistent data store), and one script message handler named "dotspec". Pass
/// what that handler receives to `readTap`. Home-screen widgets can't run a web view; they show
/// the snapshot the host saved for the image key "html".
public enum HtmlPage {
    /// Strict CSP: inline style and script only, pictures from data: only, nothing else.
    public static let csp = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:; font-src data:; media-src 'none'; connect-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'"

    /// Markup a page may not contain, in any letter case.
    public static let blockedTags = ["<script", "<iframe", "<frame", "<object", "<embed", "<form", "<link", "<meta", "<base", "<portal", "<applet"]

    /// Text a page, its CSS or its JS may not contain: ways to reach the network, storage or other pages.
    public static let blockedText = [
        "javascript:", "http:", "https:", "ftp:", "file:", "ws:", "wss:", "//", "@import", "fetch(", "xmlhttprequest", "websocket",
        "eventsource", "sendbeacon", "import(", "importscripts", "serviceworker", "sharedworker", "new worker", "localstorage",
        "sessionstorage", "indexeddb", "document.cookie", "window.open", "location", "history.", "top.", "parent.", "opener",
        "postmessage", "eval(", "new function", "settimeout(\"", "setinterval(\"", "webkit.messagehandlers", "dotspechost",
    ]

    /// True for // that starts a protocol-relative link, not a JS line comment.
    static func hasLink(_ text: String, js: Bool) -> Bool {
        let units = Array(text.utf16)
        let slash = UInt16(UInt8(ascii: "/"))
        var i = 0
        while i + 1 < units.count {
            if units[i] == slash && units[i + 1] == slash {
                let before = i > 0 ? units[i - 1] : 10
                let comment = js && [10, 32, 9, 59, 123, 125].contains(before) // \n space \t ; { }
                if !comment { return true }
                i += 2
            } else {
                i += 1
            }
        }
        return false
    }

    /// The whole document for `node`, with the theme as CSS variables (--bg, --fg, --accent, --muted).
    public static func document(_ node: HtmlNode, _ theme: Theme) -> String {
        let vars = "--bg:\(theme.bg);--fg:\(theme.fg);--accent:\(theme.accent);--muted:\(theme.muted)"
        let themeObject: [String: Any] = [
            "bg": theme.bg, "fg": theme.fg, "accent": theme.accent, "muted": theme.muted,
            "font": theme.font.rawValue, "radius": theme.radius, "pill": theme.pill,
        ]
        let themeData = (try? JSONSerialization.data(withJSONObject: themeObject, options: [.sortedKeys])) ?? Data("{}".utf8)
        let themeJson = String(decoding: themeData, as: UTF8.self).replacingOccurrences(of: "</", with: "<\\/")
        let bridge = """
        (function(){
          var send = function(m){
            try { if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.dotspec) { window.webkit.messageHandlers.dotspec.postMessage(m); return; } } catch(e) {}
            try { if (window.dotspec_android) { window.dotspec_android.postMessage(m); } } catch(e) {}
          };
          var api = { theme: \(themeJson), tap: function(action){ send(JSON.stringify(action || {})); } };
          Object.freeze(api);
          Object.defineProperty(window, 'dotspec', { value: api, writable: false, configurable: false });
        })();
        """
        var out = "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
        out += "<meta http-equiv=\"Content-Security-Policy\" content=\"\(csp)\">"
        out += "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,user-scalable=no\">"
        out += "<style>:root{\(vars)}html,body{margin:0;padding:0;background:var(--bg);color:var(--fg);font-family:-apple-system,Roboto,sans-serif;overflow:hidden;-webkit-user-select:none;user-select:none}"
        out += node.css.replacingOccurrences(of: "</", with: "<\\/")
        out += "</style><script>\(bridge)</script></head><body>"
        out += node.html
        if !node.js.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            out += "<script>" + node.js.replacingOccurrences(of: "</", with: "<\\/") + "</script>"
        }
        out += "</body></html>"
        return out
    }

    /// The tap action a page asked for, or nil when the message is not a valid tap. The action is
    /// checked by the same rules as a spec's taps, so a page can do no more than a spec can.
    public static func readTap(_ spec: DotSpec, _ message: String) -> TapAction? {
        if message.utf16.count > 4_000 { return nil }
        guard let action = try? JSONDecoder().decode(TapAction.self, from: Data(message.utf8)) else { return nil }
        var probe = spec
        probe.v = Limits.version
        probe.tap = action
        let bad = DotSpecValidator.validate(probe).errors.contains { $0.path.hasPrefix("$.tap") }
        return bad ? nil : action
    }
}
