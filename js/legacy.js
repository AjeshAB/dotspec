/*
 * Turns an old DotWidget JSON widget (versions 1 to 3) into a JavaScript widget that draws the
 * same thing. Hosts and servers run it once per stored widget; the result is plain source that
 * people and the AI maker can read and change.
 *
 *   __legacy.toJs(specJson, { name }) -> { source, notes }
 *
 * Bindings become expressions on ctx ("{{battery.level}}" -> ctx.system.battery.level), clock
 * bindings stay live through TextClock, and data sources become constants. Game nodes and html
 * nodes have no JSON-free equivalent; they are replaced by a short note and listed in notes.
 *
 * SPDX-License-Identifier: Apache-2.0
 */
"use strict";
(function (G) {
  var CLOCK = ["hm", "hm12", "ampm", "hour", "hour12", "minute"];

  function q(s) { return JSON.stringify(String(s)); }

  function toJs(specJson, options) {
    options = options || {};
    var spec = typeof specJson === "string" ? JSON.parse(specJson) : specJson;
    var notes = [];
    var uses = {};
    var data = spec.data || {};

    function bindingExpr(ns, f) {
      switch (ns) {
        case "date": return dateExpr(f);
        case "battery":
          uses.battery = true;
          if (f === "level") return "bat().level";
          if (f === "fraction") return "bat().fraction";
          if (f === "state") return "(bat().charging ? \"Charging\" : \"\")";
          break;
        case "weather":
          uses.weather = true;
          if (f === "temp" || f === "high" || f === "low") return "wx(\"" + f + "\", \"--\")";
          if (f === "condition" || f === "place") return "wx(\"" + f + "\", \"\")";
          if (f === "icon") return "wx(\"icon\", \"cloud\")";
          break;
        case "quote":
          uses.quote = true;
          return "((ctx.quote && ctx.quote." + (f === "author" ? "author" : "text") + ") || \"\")";
        default: {
          var src = data[ns];
          if (src && src.source === "countdown") return countdownExpr(src, f);
          if (src && src.source === "clock") return clockExpr(src, f);
        }
      }
      notes.push("Unknown binding {{" + ns + "." + f + "}} left empty.");
      return "\"\"";
    }

    function dateExpr(f) {
      var t = "ctx.time";
      var map = {
        day: t + ".day", day2: "pad2(" + t + ".day)", weekday: "Names.en.weekday[" + t + ".weekday - 1]",
        weekday_short: t + ".weekdayShort", month: "Names.en.month[" + t + ".month - 1]", month_short: t + ".monthShort",
        month_num: "pad2(" + t + ".month)", year: t + ".year",
        weekday_ml: "Names.ml.weekday[" + t + ".weekday - 1]", month_ml: "Names.ml.month[" + t + ".month - 1]",
        weekday_hi: "Names.hi.weekday[" + t + ".weekday - 1]", month_hi: "Names.hi.month[" + t + ".month - 1]",
        weekday_ta: "Names.ta.weekday[" + t + ".weekday - 1]", month_ta: "Names.ta.month[" + t + ".month - 1]",
        day_of_year: t + ".dayOfYear", year_progress: t + ".yearProgress", year_progress_pct: "pct(" + t + ".yearProgress)",
        month_progress: t + ".monthProgress", day_progress: t + ".dayProgress", day_progress_pct: "pct(" + t + ".dayProgress)",
      };
      if (map[f]) return map[f];
      notes.push("Unknown date field " + f + ".");
      return "\"\"";
    }

    function countdownExpr(src, f) {
      var days = "Math.max(0, ctx.daysUntil(" + q(src.to) + "))";
      switch (f) {
        case "days": return days;
        case "weeks": return "Math.floor(" + days + " / 7)";
        case "label": return q(src.label || "");
        case "date": {
          var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(src.to);
          var months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
          return q(m ? (+m[3]) + " " + months[+m[2] - 1] : "");
        }
        case "progress": return src.from ? "span(" + q(src.from) + ", " + q(src.to) + ")" : "0";
        case "progress_pct": return src.from ? "pct(span(" + q(src.from) + ", " + q(src.to) + "))" : "0";
      }
      return "\"\"";
    }

    function clockExpr(src, f) {
      var at = "ctx.at(ctx.now, " + q(src.tz) + ")";
      switch (f) {
        case "hm": return at + ".hm";
        case "hm12": return at + ".hour12 + \":\" + pad2(" + at + ".minute)";
        case "ampm": return "(" + at + ".pm ? \"PM\" : \"AM\")";
        case "hour": return "pad2(" + at + ".hour)";
        case "hour12": return at + ".hour12";
        case "minute": return "pad2(" + at + ".minute)";
        case "weekday_short": return at + ".weekdayShort";
        case "label": return q(src.label || src.tz.split("/").pop().replace(/_/g, " "));
      }
      return "\"\"";
    }

    var RE = /\{\{\s*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)\s*\}\}/g;

    /** A clock-only template stays live: returns { format, zone } for TextClock, or null. */
    function clockTemplate(template) {
      var zone = null, fmt = "", last = 0, m, ok = true, any = false;
      RE.lastIndex = 0;
      while ((m = RE.exec(template))) {
        var lit = template.slice(last, m.index);
        var ns = m[1], f = m[2], z = null;
        if (ns === "time" && CLOCK.indexOf(f) >= 0) z = "";
        else if (data[ns] && data[ns].source === "clock" && ["hm", "hm12", "ampm"].indexOf(f) >= 0) z = data[ns].tz;
        if (z === null) { fmt += lit + "\u0000" + ns + "." + f + "\u0000"; }
        else {
          if (zone !== null && zone !== z) ok = false;
          zone = z; any = true;
          fmt += lit + "{" + f + "}";
        }
        last = m.index + m[0].length;
      }
      fmt += template.slice(last);
      if (!any || !ok) return null;
      return { format: fmt, zone: zone };
    }

    function templateExpr(template) {
      var parts = [], last = 0, m;
      RE.lastIndex = 0;
      while ((m = RE.exec(template))) {
        if (m.index > last) parts.push(q(template.slice(last, m.index)));
        parts.push(bindingExpr(m[1], m[2]));
        last = m.index + m[0].length;
      }
      if (last < template.length) parts.push(q(template.slice(last)));
      if (!parts.length) return "\"\"";
      if (parts.length === 1 && parts[0][0] !== "\"") return "String(" + parts[0] + ")";
      return parts.join(" + ");
    }

    /** A format with \0ns.f\0 markers for non-clock bindings, as a JS expression. */
    function formatExpr(fmt) {
      var out = [], pieces = fmt.split("\u0000");
      for (var i = 0; i < pieces.length; i++) {
        if (i % 2 === 1) { var b = pieces[i].split("."); out.push(bindingExpr(b[0], b[1])); }
        else if (pieces[i]) out.push(q(pieces[i]));
      }
      return out.length ? out.join(" + ") : "\"\"";
    }

    function fractionExpr(v) {
      var s = String(v).trim();
      var m = /^\{\{\s*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)\s*\}\}$/.exec(s);
      if (m) return bindingExpr(m[1], m[2]);
      var n = Number(s);
      return isFinite(n) ? String(n) : "0";
    }

    function props(obj, keys) {
      var parts = [];
      keys.forEach(function (k) {
        if (obj[k] !== undefined) parts.push((/^[a-zA-Z_]\w*$/.test(k) ? k : q(k)) + ": " + JSON.stringify(obj[k]));
      });
      return parts.length ? "{ " + parts.join(", ") + " }" : null;
    }

    function tapExpr(t) {
      if (!t) return null;
      switch (t["do"]) {
        case "sheet": {
          var p = [];
          if (t.title) p.push("title: " + templateExpr(t.title));
          if (t.text) p.push("text: " + templateExpr(t.text));
          if (t.rows && t.rows.length) p.push("rows: [" + t.rows.map(function (r) { return "{ label: " + templateExpr(r.label) + ", value: " + templateExpr(r.value) + " }"; }).join(", ") + "]");
          return "sheet({ " + p.join(", ") + " })";
        }
        case "app": {
          var a = [];
          if (t.android) a.push("android: " + q(t.android));
          if (t.ios) a.push("ios: " + q(t.ios));
          if (t.title) a.push("title: " + q(t.title));
          return "openApp({ " + a.join(", ") + " })";
        }
        case "none": return "noTap()";
        case "open": return "openWidget()";
      }
      return null;
    }

    function mods(n, parent) {
      var m = [];
      var sides = ["padTop", "padBottom", "padStart", "padEnd"].some(function (k) { return n[k] !== undefined; });
      if (sides) {
        var base = n.padding || 0;
        m.push("padding({ top: " + (n.padTop !== undefined ? n.padTop : base) + ", bottom: " + (n.padBottom !== undefined ? n.padBottom : base) +
          ", start: " + (n.padStart !== undefined ? n.padStart : base) + ", end: " + (n.padEnd !== undefined ? n.padEnd : base) + " })");
      } else if (n.padding) m.push("padding(" + n.padding + ")");
      if (n.width !== undefined && n.height !== undefined) m.push("size(" + n.width + ", " + n.height + ")");
      else if (n.width !== undefined) m.push("width(" + n.width + ")");
      else if (n.height !== undefined) m.push("height(" + n.height + ")");
      if (n.gradient) m.push("background(Gradient(" + JSON.stringify(n.gradient.colors) + ", " + (n.gradient.angle === undefined ? 180 : n.gradient.angle) + "))");
      else if (n.bg) m.push("background(" + q(n.bg) + ")");
      if (n.pill) m.push("pill()");
      else if (n.radius) m.push("cornerRadius(" + n.radius + ")");
      if (n.border) m.push("border(" + (n.borderWidth || 1) + ", " + q(n.border) + ")");
      if (n.grow) m.push("weight(1)");
      if (n.fill) m.push(parent === "row" ? "fillMaxHeight()" : parent === "stack" ? "fillMaxSize()" : "fillMaxWidth()");
      var tap = tapExpr(n.tap);
      if (tap) m.push("clickable(" + tap + ")");
      return m.length ? "Modifier." + m.join(".") : null;
    }

    function leafMods(n, parent) {
      var m = [];
      if (n.grow) m.push("weight(1)");
      if (n.fill) m.push(parent === "row" ? "fillMaxHeight()" : parent === "stack" ? "fillMaxSize()" : "fillMaxWidth()");
      return m.length ? "Modifier." + m.join(".") : null;
    }

    function args(list) { return list.filter(function (x) { return x !== null && x !== undefined; }); }

    function node(n, parent, ind) {
      var pad = "  ".repeat(ind);
      var inner = "  ".repeat(ind + 1);
      switch (n.type) {
        case "column": case "row": case "stack": {
          var name = n.type === "stack" ? "Box" : n.type === "row" ? "Row" : "Column";
          var p = n.type === "stack" ? props(n, ["align"]) : props(n, ["gap", "align", "arrange"]);
          var head = args([p, mods(n, parent)]);
          var kids = (n.children || []).map(function (c) { return inner + node(c, n.type, ind + 1); });
          var all = head.map(function (h) { return inner + h; }).concat(kids);
          // An empty container has no lines, and "Column(\n,\n)" would not parse.
          if (!all.length) return name + "()";
          return name + "(\n" + all.join(",\n") + ",\n" + pad + ")";
        }
        case "spacer":
          return "Spacer(" + args([n.size !== undefined ? String(n.size) : null, leafMods(n, parent)]).join(", ") + ")";
        case "text": {
          var tp = props(n, ["style", "color", "align", "maxLines", "font", "weight", "size", "strike"]);
          var clock = clockTemplate(n.value);
          if (clock) {
            var cp = ["format: " + formatExpr(clock.format)];
            if (clock.zone) cp.push("zone: " + q(clock.zone));
            var extra = tp ? tp.slice(2, -2) : "";
            return "TextClock(" + args(["{ " + cp.join(", ") + (extra ? ", " + extra : "") + " }", leafMods(n, parent)]).join(", ") + ")";
          }
          return "Text(" + args([templateExpr(n.value), tp, leafMods(n, parent)]).join(", ") + ")";
        }
        case "icon": {
          var nm = /^\{\{/.test(n.name) ? (function () { var m = /\{\{\s*([a-z0-9_]+)\.([a-z0-9_]+)\s*\}\}/.exec(n.name); return m ? bindingExpr(m[1], m[2]) : "\"cloud\""; })() : q(n.name);
          return "Icon(" + args([nm, props(n, ["size", "color"]), leafMods(n, parent)]).join(", ") + ")";
        }
        case "progress":
          return "Progress(" + args([fractionExpr(n.value), props(n, ["kind", "color", "track", "size", "thickness", "segments"]), leafMods(n, parent)]).join(", ") + ")";
        case "shape": {
          var sh = n.shape || "dot";
          if (sh === "dot") return "Dot(" + args([props(n, ["size", "color"]), leafMods(n, parent)]).join(", ") + ")";
          if (sh === "line") {
            var lp = { thickness: n.size === undefined ? 8 : n.size, color: n.color || "accent" };
            if (n.width !== undefined) lp.length = n.width;
            if (n.radius) lp.radius = n.radius;
            if (!n.fill) lp.fill = false;
            return "Divider(" + args([props(lp, ["thickness", "color", "length", "radius", "fill"]), n.grow ? "Modifier.weight(1)" : null]).join(", ") + ")";
          }
          return "Rect(" + args([props(n, ["width", "height", "color", "radius"]), leafMods(n, parent)]).join(", ") + ")";
        }
        case "chart":
          return "Chart(" + args([JSON.stringify(n.values), props(n, ["kind", "max", "color", "dim", "track", "highlight", "height", "width", "gap", "radius", "thickness"]), leafMods(n, parent)]).join(", ") + ")";
        case "grid": {
          var gp = props(n, ["rows", "cols", "values", "cell", "gap", "shape", "color", "track"]);
          if (n.progress !== undefined) gp = (gp ? gp.slice(0, -2) + ", " : "{ ") + "progress: " + fractionExpr(n.progress) + " }";
          return "Grid(" + args([gp, leafMods(n, parent)]).join(", ") + ")";
        }
        case "dotmatrix": {
          var dp = props(n, ["dot", "gap", "shape", "color", "off"]);
          var ck = clockTemplate(n.value);
          if (ck && /^(\{hm\}|\{hm12\}|\{hour\}|\{minute\}|\{hour12\})(:?\{minute\})?$/.test(ck.format)) {
            var f = ck.format.replace(/[{}]/g, "");
            var dpz = "format: " + q(f === "hm" || f === "hm12" ? f : "hm") + (ck.zone ? ", zone: " + q(ck.zone) : "");
            return "DotMatrix(" + args(["null", "{ " + dpz + (dp ? ", " + dp.slice(2, -2) : "") + " }", leafMods(n, parent)]).join(", ") + ")";
          }
          return "DotMatrix(" + args([templateExpr(n.value), dp, leafMods(n, parent)]).join(", ") + ")";
        }
        case "clock": {
          var c = {};
          ["size", "face", "hands", "accent", "ticks", "tickColor"].forEach(function (k) { if (n[k] !== undefined) c[k] = n[k]; });
          if (n.zone && data[n.zone]) c.zone = data[n.zone].tz;
          return "AnalogClock(" + args([props(c, ["size", "face", "hands", "accent", "ticks", "tickColor", "zone"]), leafMods(n, parent)]).join(", ") + ")";
        }
        case "image":
          return "Image(" + args([q(n.src), props(n, ["width", "height", "fit", "radius", "pill", "scrim", "blur"]), leafMods(n, parent)]).join(", ") + ")";
        case "game":
          notes.push("A game node was replaced by a note: write the game as JavaScript actions.");
          return "Text(\"Game\", { style: \"caption\", color: \"muted\" })";
        case "html":
          notes.push("An html node was replaced by its label.");
          return "Text(" + q(n.label || "Page") + ", { style: \"caption\", color: \"muted\" })";
      }
      notes.push("Unknown node type " + n.type + ".");
      return "Spacer()";
    }

    var body = node(spec.root, "root", 2);
    var rootTap = tapExpr(spec.tap);
    if (rootTap) {
      // The widget's own tap goes on its root.
      if (/^(Column|Row|Box)\(\n/.test(body)) body = body.replace(/^(Column|Row|Box)\(\n/, function (m) { return m + "      Modifier.clickable(" + rootTap + "),\n"; });
      else body = "Box(Modifier.fillMaxSize().clickable(" + rootTap + "),\n      " + body + ")";
    }
    var t = spec.theme || {};
    var theme = props(t, ["bg", "fg", "accent", "muted", "font", "radius", "pill"]);
    var helpers = [];
    var src = body;
    if (/\bbat\(\)/.test(src)) helpers.push("    const bat = () => ctx.system.battery || { level: \"--\", fraction: 0, charging: false };");
    if (/\bwx\(/.test(src)) helpers.push("    const wx = (k, d) => (ctx.weather && ctx.weather[k] !== undefined ? ctx.weather[k] : d);");
    if (/\bpct\(/.test(src)) helpers.push("    const pct = (f) => Math.max(0, Math.min(100, Math.floor(f * 100)));");
    if (/\bspan\(/.test(src)) helpers.push("    const span = (from, to) => { const total = ctx.daysUntil(to) - ctx.daysUntil(from); return total <= 0 ? 1 : Math.max(0, Math.min(1, -ctx.daysUntil(from) / total)); };");
    var lines = [];
    lines.push("// Converted from a DotWidget JSON widget.");
    lines.push("widget({");
    lines.push("  name: " + q(options.name || "Widget") + ",");
    lines.push("  sizes: [" + q(spec.size || "small") + "],");
    var u = Object.keys(uses);
    if (u.length) lines.push("  uses: [" + u.map(q).join(", ") + "],");
    if (theme) lines.push("  theme: " + theme + ",");
    lines.push("  render(ctx) {");
    helpers.forEach(function (h) { lines.push(h); });
    lines.push("    return " + body + ";");
    lines.push("  },");
    lines.push("});");
    return { source: lines.join("\n") + "\n", notes: notes };
  }

  G.__legacy = Object.freeze({ toJs: toJs });
})(globalThis);
