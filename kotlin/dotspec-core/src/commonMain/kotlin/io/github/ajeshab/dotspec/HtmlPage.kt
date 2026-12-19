package io.github.ajeshab.dotspec

import kotlinx.serialization.json.Json

/**
 * Checks for v3 html nodes. The host runs the page in a WebView with no network, files,
 * storage or bridge (see [HtmlPage]); these checks are a second fence and keep specs small.
 */
internal object HtmlRules {
    /** Markup a page may not contain, in any letter case. */
    val blockedTags = listOf("<script", "<iframe", "<frame", "<object", "<embed", "<form", "<link", "<meta", "<base", "<portal", "<applet")

    /** Text a page, its CSS or its JS may not contain: ways to reach the network, storage or other pages. */
    val blockedText = listOf(
        "javascript:", "http:", "https:", "ftp:", "file:", "ws:", "wss:", "//", "@import",
        "fetch(", "xmlhttprequest", "websocket", "eventsource", "sendbeacon", "import(", "importscripts",
        "serviceworker", "sharedworker", "new worker", "localstorage", "sessionstorage", "indexeddb", "document.cookie",
        "window.open", "location", "history.", "top.", "parent.", "opener", "postmessage", "eval(", "new function", "settimeout(\"", "setinterval(\"",
        "webkit.messagehandlers", "dotspechost",
    )

    fun check(node: HtmlNode, path: String, issues: MutableList<Issue>) {
        fun err(p: String, msg: String) { issues += Issue(p, "html", msg) }
        fun size(p: String, s: String, max: Int) { if (s.length > max) err(p, "At most $max characters (found ${s.length}).") }
        size("$path.html", node.html, Limits.HTML_MAX)
        size("$path.css", node.css, Limits.CSS_MAX)
        size("$path.js", node.js, Limits.JS_MAX)
        if (node.html.isBlank()) err("$path.html", "An html node needs some markup.")
        val html = node.html.lowercase()
        blockedTags.firstOrNull { it in html }?.let { err("$path.html", "\"$it>\" is not allowed. Put scripts in js; pages can't load other pages, forms or files.") }
        listOf("html" to node.html, "css" to node.css, "js" to node.js).forEach { (field, text) ->
            val low = text.lowercase()
            // Comments in JS and CSS use // and /* */; allow // only at the start of a JS comment line.
            val hit = blockedText.firstOrNull { b ->
                if (b == "//") hasLink(low, field == "js") else b in low
            }
            if (hit != null) err("$path.$field", "\"$hit\" is not allowed. Pages run offline: no links, network, storage, other windows or eval.")
        }
        node.height?.let { if (it < Limits.BOX_MIN || it > Limits.BOX_MAX) issues += Issue("$path.height", "range", "height goes from ${Limits.BOX_MIN} to ${Limits.BOX_MAX}.") }
        node.label?.let { if (it.length > Limits.LABEL_MAX_LEN) issues += Issue("$path.label", "length", "Text is ${it.length} characters; the limit is ${Limits.LABEL_MAX_LEN}.") }
    }

    /** True for // that starts a protocol-relative link, not a JS line comment. */
    private fun hasLink(text: String, js: Boolean): Boolean {
        var i = text.indexOf("//")
        while (i >= 0) {
            val before = if (i > 0) text[i - 1] else '\n'
            val comment = js && (before == '\n' || before == ' ' || before == '\t' || before == ';' || before == '{' || before == '}')
            if (!comment) return true
            i = text.indexOf("//", i + 2)
        }
        return false
    }
}

/**
 * Builds the page a host loads for an [HtmlNode], and reads what the page sends back.
 *
 * Hosts must load it with JavaScript on and everything else off: no network (the page's CSP
 * also blocks it), no file or content access, no storage, no zoom, no new windows. The only
 * way out is one message channel named `dotspec`: Android `addWebMessageListener` or
 * `addJavascriptInterface` under that name, iOS `webkit.messageHandlers.dotspec`. Hand every
 * message to [readTap] and act only on what it returns.
 */
object HtmlPage {
    /** Strict CSP: inline style and script only, pictures from data: only, nothing else. */
    const val CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:; font-src data:; media-src 'none'; connect-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'"

    /** The whole document for [node], with the theme as CSS variables (--bg, --fg, --accent, --muted). */
    fun document(node: HtmlNode, theme: Theme): String {
        val vars = "--bg:${theme.bg};--fg:${theme.fg};--accent:${theme.accent};--muted:${theme.muted}"
        val themeJson = Json { encodeDefaults = true }.encodeToString(Theme.serializer(), theme)
        val bridge = """
            (function(){
              var send = function(m){
                try { if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.dotspec) { window.webkit.messageHandlers.dotspec.postMessage(m); return; } } catch(e) {}
                try { if (window.dotspec_android) { window.dotspec_android.postMessage(m); } } catch(e) {}
              };
              var api = { theme: ${themeJson.replace("</", "<\\/")}, tap: function(action){ send(JSON.stringify(action || {})); } };
              Object.freeze(api);
              Object.defineProperty(window, 'dotspec', { value: api, writable: false, configurable: false });
            })();
        """.trimIndent()
        return buildString {
            append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
            append("<meta http-equiv=\"Content-Security-Policy\" content=\"").append(CSP).append("\">")
            append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,user-scalable=no\">")
            append("<style>:root{").append(vars).append("}html,body{margin:0;padding:0;background:var(--bg);color:var(--fg);font-family:-apple-system,Roboto,sans-serif;overflow:hidden;-webkit-user-select:none;user-select:none}")
            append(node.css.replace("</", "<\\/"))
            append("</style><script>").append(bridge).append("</script></head><body>")
            append(node.html)
            if (node.js.isNotBlank()) append("<script>").append(node.js.replace("</", "<\\/")).append("</script>")
            append("</body></html>")
        }
    }

    private val json = Json { ignoreUnknownKeys = false; isLenient = false }

    /**
     * The tap action a page asked for, or null when the message is not a valid tap.
     * The action is checked by the same rules as a spec's taps, so a page can do no more than a spec can.
     */
    fun readTap(spec: DotSpec, message: String): TapAction? {
        if (message.length > 4_000) return null
        val action = runCatching { json.decodeFromString(TapAction.serializer(), message) }.getOrNull() ?: return null
        val probe = spec.copy(v = Limits.VERSION, tap = action)
        val bad = DotSpecValidator.validate(probe).errors.any { it.path.startsWith("$.tap") }
        return if (bad) null else action
    }
}
