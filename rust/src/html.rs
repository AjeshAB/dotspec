//! v3 html nodes: the same checks as HtmlRules in HtmlPage.kt (code `html`), and the page a
//! host app loads, with the same sandbox (see [`CSP`]).

use crate::model::HtmlNode;
use crate::validate::limits::*;
use crate::validate::{len16, Report};

/// Markup a page may not contain, in any letter case.
pub const BLOCKED_TAGS: [&str; 11] =
    ["<script", "<iframe", "<frame", "<object", "<embed", "<form", "<link", "<meta", "<base", "<portal", "<applet"];

/// Text a page, its CSS or its JS may not contain: ways to reach the network, storage or other pages.
pub const BLOCKED_TEXT: [&str; 36] = [
    "javascript:", "http:", "https:", "ftp:", "file:", "ws:", "wss:", "//", "@import", "fetch(", "xmlhttprequest", "websocket",
    "eventsource", "sendbeacon", "import(", "importscripts", "serviceworker", "sharedworker", "new worker", "localstorage",
    "sessionstorage", "indexeddb", "document.cookie", "window.open", "location", "history.", "top.", "parent.", "opener",
    "postmessage", "eval(", "new function", "settimeout(\"", "setinterval(\"", "webkit.messagehandlers", "dotspechost",
];

/// The page's Content Security Policy: inline style and script only, pictures from data: only.
pub const CSP: &str = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:; font-src data:; media-src 'none'; connect-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'";

pub(crate) fn check(node: &HtmlNode, path: &str, r: &mut Report) {
    let size = |r: &mut Report, p: String, s: &str, max: usize| {
        let n = len16(s);
        if n > max {
            r.error(p, "html", format!("At most {max} characters (found {n})."));
        }
    };
    size(r, format!("{path}.html"), &node.html, HTML_MAX);
    size(r, format!("{path}.css"), &node.css, CSS_MAX);
    size(r, format!("{path}.js"), &node.js, JS_MAX);
    if node.html.trim().is_empty() {
        r.error(format!("{path}.html"), "html", "An html node needs some markup.");
    }
    let html = node.html.to_lowercase();
    if let Some(tag) = BLOCKED_TAGS.iter().find(|t| html.contains(*t)) {
        r.error(
            format!("{path}.html"),
            "html",
            format!("\"{tag}>\" is not allowed. Put scripts in js; pages can't load other pages, forms or files."),
        );
    }
    for (field, text) in [("html", &node.html), ("css", &node.css), ("js", &node.js)] {
        let low = text.to_lowercase();
        let hit = BLOCKED_TEXT.iter().find(|b| if **b == "//" { has_link(&low, field == "js") } else { low.contains(*b) });
        if let Some(hit) = hit {
            r.error(
                format!("{path}.{field}"),
                "html",
                format!("\"{hit}\" is not allowed. Pages run offline: no links, network, storage, other windows or eval."),
            );
        }
    }
    if let Some(h) = node.height {
        if !(BOX.0..=BOX.1).contains(&h) {
            r.error(format!("{path}.height"), "range", format!("height goes from {} to {}.", BOX.0, BOX.1));
        }
    }
    if let Some(l) = &node.label {
        let n = len16(l);
        if n > LABEL_MAX_LEN {
            r.error(format!("{path}.label"), "length", format!("Text is {n} characters; the limit is {LABEL_MAX_LEN}."));
        }
    }
}

/// True for // that starts a protocol-relative link, not a JS line comment.
fn has_link(text: &str, js: bool) -> bool {
    let b = text.as_bytes();
    let mut from = 0;
    while let Some(off) = text[from..].find("//") {
        let i = from + off;
        let before = if i > 0 { b[i - 1] } else { b'\n' };
        let comment = js && matches!(before, b'\n' | b' ' | b'\t' | b';' | b'{' | b'}');
        if !comment {
            return true;
        }
        from = i + 2;
    }
    false
}
