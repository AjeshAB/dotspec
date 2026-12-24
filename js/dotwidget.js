/*
 * DotWidget runtime: home-screen widgets written in JavaScript.
 *
 * A widget is one script that calls widget({ ... }). Its render(ctx) function builds a tree with
 * Compose-style functions (Column, Row, Text, Modifier.padding(16), ...). This runtime turns that
 * tree into the small node tree the native renderers draw (Jetpack Glance on Android, SwiftUI and
 * WidgetKit on iOS, Compose in apps). The native side never runs JavaScript while it draws: hosts
 * call render, cache the tree, and draw from the cache.
 *
 * Hosts load this file first, then the widget's source, then call the entry points on
 * globalThis.__dotwidget. Every value that crosses between JavaScript and the host is a JSON string.
 *
 * Host functions, provided by the native side on globalThis.__host:
 *   input()                  the JSON input for the current call
 *   log(message)             debug output
 *   dateParts(ms, zone)      JSON of { year, month, day, hour, minute, second, weekday, offset }
 *   fetch(url, optionsJson)  (optional, async) JSON of { status, body } or { error }
 *
 * Plain ES2020, no modules, no Intl: it runs the same in QuickJS (Android, JVM, Rust) and
 * JavaScriptCore (iOS).
 *
 * SPDX-License-Identifier: Apache-2.0
 */
"use strict";
(function (G) {
  var RUNTIME_VERSION = 5;

  // ------------------------------------------------------------------------------------------
  // Limits (kept in step with Limits.kt). Values outside them are clamped with a warning, so a
  // widget keeps drawing instead of failing on a small mistake.

  var L = {
    padding: 32, gap: 24, radius: 32, spacer: 48, text: 120, label: 40, maxLines: [1, 4],
    icon: [12, 64], ring: [16, 160], thickness: [2, 16], shape: [1, 64], rect: [1, 320],
    box: [1, 360], textSize: [8, 120], segments: 60, chartValues: [2, 32], chartSize: [16, 240],
    chartGap: 12, chartRadius: 16, line: [1, 8], gridRows: 16, gridCols: 32, gridCells: 400,
    cell: [2, 32], cellGap: 12, dotText: 48, dot: [1, 12], dotGap: 6, clock: [32, 240], blur: 24,
    border: [1, 4], children: 10, nodes: 80, depth: 8, palette: 8, sheetRows: 6, state: 65536,
    actionName: /^[A-Za-z_][A-Za-z0-9_]{0,31}$/, args: 256, timeline: 48,
    longText: 512, fetchBody: 16384, apiData: 24576, picks: 24,
  };
  var METHODS = ["GET", "POST"];
  var STYLES = ["display", "headline", "title", "body", "caption", "label"];
  var WEIGHTS = ["thin", "light", "regular", "medium", "semibold", "bold", "black"];
  var FONTS = ["sans", "serif", "mono", "condensed", "noto_sans_malayalam", "noto_sans_devanagari", "noto_sans_tamil"];
  var ALIGN = ["start", "center", "end"];
  var STACK_ALIGN = ["top_start", "top", "top_end", "start", "center", "end", "bottom_start", "bottom", "bottom_end"];
  var ICONS = [
    "sun", "moon", "cloud", "rain", "snow", "bolt", "drop", "battery", "heart", "star", "sparkle", "check",
    "clock", "calendar", "pin", "music", "play", "pause", "plus", "arrow_up", "arrow_down", "arrow_right",
    "circle", "check_circle", "flame", "mail", "wifi", "bell", "home", "lock", "person", "bed",
  ];
  var SIZES = ["small", "medium", "large"];
  var SIZE_DP = { small: [170, 170], medium: [360, 170], large: [360, 380] };
  var TOKENS = ["bg", "fg", "accent", "muted"];
  var HEX = /^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$/;
  var CLOCK_FORMATS = ["hm", "hm12", "ampm", "hour", "hour12", "minute"];
  var CAPABILITIES = ["battery", "storage", "memory", "network", "power", "audio", "alarm", "dnd", "device", "weather", "quote", "location"];
  var URLISH = /(:\/\/|www\.|\b[a-z0-9-]+\.(com|net|org|in|io|app|xyz|me|co|ly|link|gg|tv)\b)/gi;
  var CONTROL = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

  var warnings = null; // collected per call
  var secretValues = []; // values of Param.secret params in the running call, never drawn

  function warn(path, message) {
    if (warnings && warnings.length < 50) warnings.push({ path: path, message: message });
  }

  function isObj(x) { return x !== null && typeof x === "object" && !Array.isArray(x); }

  function clamp(path, v, lo, hi) {
    if (typeof v !== "number" || !isFinite(v)) { warn(path, "Expected a number, got " + typeof v + "."); return lo; }
    var r = Math.round(v);
    if (r < lo || r > hi) { warn(path, "Must be between " + lo + " and " + hi + " (got " + v + ")."); r = Math.min(hi, Math.max(lo, r)); }
    return r;
  }

  function oneOf(path, v, list, fallback) {
    if (list.indexOf(v) >= 0) return v;
    if (v !== undefined) warn(path, "Use one of " + list.join(", ") + " (got " + JSON.stringify(v) + ").");
    return fallback;
  }

  function color(path, v, fallback) {
    if (v === undefined || v === null) return fallback;
    if (typeof v === "string") {
      if (TOKENS.indexOf(v) >= 0 || HEX.test(v)) return v;
      var short = /^#([0-9A-Fa-f])([0-9A-Fa-f])([0-9A-Fa-f])$/.exec(v);
      if (short) return "#" + short[1] + short[1] + short[2] + short[2] + short[3] + short[3];
    }
    warn(path, "Colours are #RRGGBB, #RRGGBBAA or bg, fg, accent, muted (got " + JSON.stringify(v) + ").");
    return fallback;
  }

  /** Text shown on screen: never a binding, a control character or a clickable-looking link. */
  function cleanText(path, v, max) {
    var s = v === undefined || v === null ? "" : String(v);
    s = s.replace(CONTROL, "").replace(/\{\{/g, "{ {").replace(/\}\}/g, "} }");
    for (var i = 0; i < secretValues.length; i++) {
      if (s.indexOf(secretValues[i]) >= 0) s = s.split(secretValues[i]).join("\u2022\u2022\u2022\u2022");
    }
    if (URLISH.test(s)) {
      URLISH.lastIndex = 0;
      s = s.replace(URLISH, function (m) { return m.replace(/\./g, "\u2024").replace("://", "\u2236//"); });
    }
    URLISH.lastIndex = 0;
    if (s.length > max) { warn(path, "Text is " + s.length + " characters; cut to " + max + "."); s = s.slice(0, max - 1) + "\u2026"; }
    return s;
  }

  // ------------------------------------------------------------------------------------------
  // Modifier: an immutable chain, like Compose.

  function Mod(list) { this.list = list; }
  function chain(name) {
    return function () {
      var args = Array.prototype.slice.call(arguments);
      return new Mod(this.list.concat([[name, args]]));
    };
  }
  ["padding", "size", "width", "height", "fillMaxWidth", "fillMaxHeight", "fillMaxSize", "weight",
    "background", "cornerRadius", "clip", "pill", "border", "clickable"].forEach(function (k) {
    Mod.prototype[k] = chain(k);
  });
  Mod.prototype.then = function (other) { return new Mod(this.list.concat(other && other.list ? other.list : [])); };
  var Modifier = new Mod([]);

  function Gradient(colors, angle) { return { __gradient: true, colors: colors, angle: angle === undefined ? 180 : angle }; }

  // ------------------------------------------------------------------------------------------
  // UI nodes. Each builder returns { __ui, kind, props, mod, kids, value }.

  function UI(kind, props, mod, kids, value) {
    this.kind = kind; this.props = props || {}; this.mod = mod || Modifier; this.kids = kids || []; this.value = value;
  }

  function splitArgs(args, allowKids) {
    var props = {}, mod = Modifier, kids = [];
    function take(a) {
      if (a === null || a === undefined || a === false || a === true) return;
      if (Array.isArray(a)) { a.forEach(take); return; }
      if (a instanceof Mod) { mod = mod.then(a); return; }
      if (a instanceof UI) { if (allowKids) kids.push(a); else warn("$", "A " + "leaf can't have children."); return; }
      if (typeof a === "string" || typeof a === "number") { if (allowKids) kids.push(Text(a)); return; }
      if (isObj(a)) { for (var k in a) props[k] = a[k]; }
    }
    args.forEach(take);
    return { props: props, mod: mod, kids: kids };
  }

  function container(kind) {
    return function () {
      var s = splitArgs(Array.prototype.slice.call(arguments), true);
      return new UI(kind, s.props, s.mod, s.kids);
    };
  }

  function leaf(kind, firstIsValue) {
    return function (first) {
      var rest = Array.prototype.slice.call(arguments, firstIsValue ? 1 : 0);
      var s = splitArgs(rest, false);
      return new UI(kind, s.props, s.mod, [], firstIsValue ? first : undefined);
    };
  }

  var Column = container("column");
  var Row = container("row");
  var Box = container("box");
  var Card = function () {
    var s = splitArgs(Array.prototype.slice.call(arguments), true);
    var p = s.props;
    var mod = Modifier.background(p.color || "muted").cornerRadius(p.radius === undefined ? 16 : p.radius).padding(p.padding === undefined ? 12 : p.padding).then(s.mod);
    var props = { gap: p.gap, align: p.align, arrange: p.arrange };
    return new UI("column", props, mod, s.kids);
  };
  var Spacer = function (size) {
    var rest = Array.prototype.slice.call(arguments, typeof size === "number" ? 1 : 0);
    var s = splitArgs(rest, false);
    return new UI("spacer", s.props, s.mod, [], typeof size === "number" ? size : undefined);
  };
  var Text = leaf("text", true);
  var Icon = leaf("icon", true);
  var Image = leaf("image", true);
  var Progress = leaf("progress", true);
  var ProgressBar = function (v) { return withProps(Progress.apply(null, arguments), { kind: "bar" }); };
  var ProgressRing = function (v) { return withProps(Progress.apply(null, arguments), { kind: "ring" }); };
  var ProgressArc = function (v) { return withProps(Progress.apply(null, arguments), { kind: "arc" }); };
  var Chart = leaf("chart", true);
  var Grid = leaf("grid", false);
  var Board = leaf("board", false);
  var DotMatrix = leaf("dotmatrix", true);
  var AnalogClock = leaf("clock", false);
  var TextClock = leaf("textclock", false);
  var Divider = leaf("divider", false);
  var Dot = leaf("dot", false);
  var Rect = leaf("rect", false);

  function withProps(ui, extra) { for (var k in extra) if (ui.props[k] === undefined) ui.props[k] = extra[k]; return ui; }

  function Button(label, onClick) {
    var s = splitArgs(Array.prototype.slice.call(arguments, 2), false);
    var p = s.props;
    var kids = [];
    if (p.icon) kids.push(Icon(p.icon, { size: p.iconSize || 16, color: p.textColor || "bg" }));
    if (label !== undefined && label !== null && label !== "") {
      kids.push(Text(label, { style: p.style || "label", color: p.textColor || "bg", maxLines: 1, align: "center", weight: p.weight }));
    }
    var mod = Modifier.background(p.color || "accent").cornerRadius(p.radius === undefined ? 12 : p.radius)
      .padding({ horizontal: p.padH === undefined ? 12 : p.padH, vertical: p.padV === undefined ? 8 : p.padV });
    if (onClick) mod = mod.clickable(onClick);
    return new UI("row", { gap: 6, align: "center", arrange: "center" }, mod.then(s.mod), kids);
  }

  function IconButton(icon, onClick) {
    var s = splitArgs(Array.prototype.slice.call(arguments, 2), false);
    var p = s.props;
    var size = p.size || 20;
    var mod = Modifier.background(p.color || "muted").pill().padding(p.padding === undefined ? 8 : p.padding);
    if (onClick) mod = mod.clickable(onClick);
    return new UI("box", { align: "center" }, mod.then(s.mod), [Icon(icon, { size: size, color: p.iconColor || "fg" })]);
  }

  // ------------------------------------------------------------------------------------------
  // Taps

  function action(name, args) { return { __tap: "action", name: name, args: args === undefined ? {} : args }; }
  function openApp(opts) { opts = opts || {}; return { __tap: "app", android: opts.android, ios: opts.ios, title: opts.title }; }
  function sheet(opts) { opts = opts || {}; return { __tap: "sheet", title: opts.title, text: opts.text, rows: opts.rows }; }
  function openWidget() { return { __tap: "open" }; }
  function noTap() { return { __tap: "none" }; }

  function lowerTap(path, t) {
    if (!t || !t.__tap) { warn(path, "clickable takes action(...), sheet(...), openApp(...), openWidget() or noTap()."); return undefined; }
    switch (t.__tap) {
      case "action": {
        if (typeof t.name !== "string" || !L.actionName.test(t.name)) { warn(path, "Action names are letters, digits and _ (got " + JSON.stringify(t.name) + ")."); return undefined; }
        if (def && (!def.actions || typeof def.actions[t.name] !== "function")) warn(path, "No action named " + t.name + " in actions.");
        var args = JSON.stringify(t.args === undefined ? {} : t.args);
        if (!isObj(t.args)) { warn(path, "Action args must be an object."); args = "{}"; }
        if (args.length > L.args) { warn(path, "Action args are " + args.length + " characters; the limit is " + L.args + "."); args = "{}"; }
        var out = { "do": "action", name: t.name };
        if (args !== "{}") out.args = args;
        return out;
      }
      case "app": {
        var a = { "do": "app" };
        if (t.android) a.android = String(t.android);
        if (t.ios) a.ios = String(t.ios);
        if (t.title) a.title = cleanText(path + ".title", t.title, L.label);
        return a;
      }
      case "sheet": {
        var sh = { "do": "sheet" };
        if (t.title) sh.title = cleanText(path + ".title", t.title, L.label);
        if (t.text) sh.text = cleanText(path + ".text", t.text, L.text);
        if (Array.isArray(t.rows) && t.rows.length) {
          if (t.rows.length > L.sheetRows) warn(path + ".rows", "At most " + L.sheetRows + " rows.");
          sh.rows = t.rows.slice(0, L.sheetRows).map(function (r, i) {
            return { label: cleanText(path + ".rows[" + i + "].label", r.label, L.label), value: cleanText(path + ".rows[" + i + "].value", r.value, L.label) };
          });
        }
        if (!sh.title && !sh.text && !sh.rows) sh.title = " ";
        return sh;
      }
      case "open": return { "do": "open" };
      case "none": return { "do": "none" };
    }
    return undefined;
  }

  // ------------------------------------------------------------------------------------------
  // Lowering: UI tree -> DotWidget node tree.

  var lowering = null; // { count, zones: { tz: key }, data: {} }

  function readMods(ui, path) {
    var box = { pad: {}, has: false };
    var layout = { fillW: false, fillH: false, weight: false };
    ui.mod.list.forEach(function (entry) {
      var name = entry[0], a = entry[1];
      var p = path + "." + name;
      switch (name) {
        case "padding":
          box.has = true;
          if (isObj(a[0])) {
            var o = a[0];
            if (o.horizontal !== undefined) { box.pad.start = o.horizontal; box.pad.end = o.horizontal; }
            if (o.vertical !== undefined) { box.pad.top = o.vertical; box.pad.bottom = o.vertical; }
            ["top", "bottom", "start", "end"].forEach(function (k) { if (o[k] !== undefined) box.pad[k] = o[k]; });
            if (o.all !== undefined) box.pad.all = o.all;
          } else if (a.length >= 2) {
            box.pad.start = a[0]; box.pad.end = a[0]; box.pad.top = a[1]; box.pad.bottom = a[1];
          } else {
            box.pad.all = a[0];
          }
          break;
        case "size": box.width = a[0]; box.height = a.length > 1 ? a[1] : a[0]; break;
        case "width": box.width = a[0]; break;
        case "height": box.height = a[0]; break;
        case "fillMaxWidth": layout.fillW = true; break;
        case "fillMaxHeight": layout.fillH = true; break;
        case "fillMaxSize": layout.fillW = true; layout.fillH = true; break;
        case "weight": layout.weight = true; break;
        case "background": box.has = true; box.background = a[0]; break;
        case "cornerRadius": case "clip": box.has = true; box.radius = a[0]; break;
        case "pill": box.has = true; box.pill = true; break;
        case "border": box.has = true; box.borderWidth = a[0]; box.border = a[1] === undefined ? "muted" : a[1]; break;
        case "clickable": box.has = true; box.tap = a[0]; break;
        default: warn(p, "Unknown modifier.");
      }
    });
    return { box: box, layout: layout };
  }

  function applyLayout(out, layout, parent) {
    // Map Compose-style fill and weight onto the tree's grow (main axis) and fill (cross axis).
    if (parent === "column") {
      if (layout.fillW) out.fill = true;
      if (layout.fillH || layout.weight) out.grow = true;
    } else if (parent === "row") {
      if (layout.fillW || layout.weight) out.grow = true;
      if (layout.fillH) out.fill = true;
    } else if (parent === "stack") {
      if (layout.fillW || layout.fillH) out.fill = true;
    }
  }

  function applyBox(out, box, path) {
    var pd = box.pad;
    if (pd.all !== undefined) out.padding = clamp(path + ".padding", pd.all, 0, L.padding);
    if (pd.top !== undefined) out.padTop = clamp(path + ".padding.top", pd.top, 0, L.padding);
    if (pd.bottom !== undefined) out.padBottom = clamp(path + ".padding.bottom", pd.bottom, 0, L.padding);
    if (pd.start !== undefined) out.padStart = clamp(path + ".padding.start", pd.start, 0, L.padding);
    if (pd.end !== undefined) out.padEnd = clamp(path + ".padding.end", pd.end, 0, L.padding);
    if (box.background !== undefined && box.background !== null) {
      var b = box.background;
      if (b && b.__gradient) {
        var cs = (Array.isArray(b.colors) ? b.colors : []).slice(0, 3).map(function (c, i) { return color(path + ".gradient[" + i + "]", c, "accent"); });
        while (cs.length < 2) cs.push(cs[0] || "accent");
        out.gradient = { colors: cs, angle: ((Math.round(b.angle) % 360) + 360) % 360 };
      } else {
        out.bg = color(path + ".background", b, undefined);
      }
    }
    if (box.radius !== undefined) out.radius = clamp(path + ".cornerRadius", box.radius, 0, L.radius);
    if (box.pill) out.pill = true;
    if (box.border !== undefined) {
      out.border = color(path + ".border", box.border, "muted");
      out.borderWidth = clamp(path + ".border", box.borderWidth === undefined ? 1 : box.borderWidth, L.border[0], L.border[1]);
    }
    if (box.width !== undefined) out.width = clamp(path + ".width", box.width, L.box[0], L.box[1]);
    if (box.height !== undefined) out.height = clamp(path + ".height", box.height, L.box[0], L.box[1]);
    if (box.tap !== undefined) { var t = lowerTap(path + ".clickable", box.tap); if (t) out.tap = t; }
  }

  function num(v) { return typeof v === "number" && isFinite(v); }

  function fraction(path, v) {
    var f = Number(v);
    if (!isFinite(f)) { warn(path, "Progress needs a number from 0 to 1."); f = 0; }
    if (f < 0 || f > 1) f = Math.min(1, Math.max(0, f));
    var s = String(Math.round(f * 10000) / 10000);
    return s === "1" ? "1.0" : (s.indexOf(".") < 0 ? s + ".0" : s);
  }

  function zoneKey(path, zone) {
    if (zone === undefined || zone === null || zone === "") return undefined;
    if (typeof zone !== "string" || zone.length > 40) { warn(path, "zone is an IANA time zone like Asia/Dubai."); return undefined; }
    if (lowering.zones[zone]) return lowering.zones[zone];
    var n = Object.keys(lowering.zones).length;
    if (n >= 4) { warn(path, "At most 4 other time zones in one widget."); return undefined; }
    var key = "z" + n;
    lowering.zones[zone] = key;
    lowering.data[key] = { source: "clock", tz: zone };
    return key;
  }

  /** Lowers one node. parent is the tree kind of the parent container (or "root"). */
  function lower(ui, parent, path, depth) {
    if (!(ui instanceof UI)) {
      if (typeof ui === "string" || typeof ui === "number") ui = Text(ui);
      else { warn(path, "render must return Column, Row, Box, Text or another builder (got " + typeof ui + ")."); return { type: "spacer" }; }
    }
    lowering.count++;
    var m = readMods(ui, path);
    var p = ui.props;
    var k = ui.kind;
    var isContainer = k === "column" || k === "row" || k === "box";
    var out;

    if (isContainer) {
      var type = k === "box" ? "stack" : k;
      out = { type: type };
      if (type === "stack") {
        if (p.align !== undefined) out.align = oneOf(path + ".align", p.align, STACK_ALIGN, "center");
      } else {
        if (p.gap !== undefined) out.gap = clamp(path + ".gap", p.gap, 0, L.gap);
        if (p.align !== undefined) out.align = oneOf(path + ".align", p.align, ALIGN, type === "row" ? "center" : "start");
        if (p.arrange !== undefined) out.arrange = oneOf(path + ".arrange", p.arrange, ALIGN, "start");
      }
      applyBox(out, m.box, path);
      var kids = ui.kids;
      if (kids.length > L.children) { warn(path, "At most " + L.children + " children in one box; group them in a Row or Column."); kids = kids.slice(0, L.children); }
      out.children = kids.map(function (c, i) { return lower(c, type, path + ".children[" + i + "]", depth + 1); });
      if (!out.children.length) out.children = [];
      applyLayout(out, m.layout, parent);
      return out;
    }

    out = leafNode(ui, path);
    // A leaf with box modifiers (padding, background, border, tap, or a size it can't take
    // itself) is wrapped in a Box that carries them.
    var takesSize = out.type === "shape" || out.type === "image" || out.type === "chart" || (out.type === "spacer");
    var needsWrap = m.box.has || ((m.box.width !== undefined || m.box.height !== undefined) && !takesSize);
    if (needsWrap) {
      lowering.count++;
      var wrap = { type: "stack" };
      applyBox(wrap, m.box, path);
      wrap.children = [out];
      applyLayout(wrap, m.layout, parent);
      return wrap;
    }
    if (takesSize) {
      if (m.box.width !== undefined) out.width = clamp(path + ".width", m.box.width, out.type === "chart" ? L.chartSize[0] : 1, out.type === "shape" ? L.rect[1] : L.box[1]);
      if (m.box.height !== undefined) {
        if (out.type === "spacer") out.size = clamp(path + ".height", m.box.height, 0, L.spacer);
        else out.height = clamp(path + ".height", m.box.height, out.type === "chart" ? L.chartSize[0] : 1, out.type === "chart" ? L.chartSize[1] : out.type === "shape" ? L.rect[1] : L.box[1]);
      }
      if (out.type === "spacer") delete out.width;
    }
    applyLayout(out, m.layout, parent);
    return out;
  }

  function textProps(out, p, path) {
    if (p.style !== undefined) out.style = oneOf(path + ".style", p.style, STYLES, "body");
    if (p.color !== undefined) out.color = color(path + ".color", p.color, "fg");
    if (p.align !== undefined) out.align = oneOf(path + ".align", p.align, ALIGN, "start");
    if (p.maxLines !== undefined) out.maxLines = clamp(path + ".maxLines", p.maxLines, L.maxLines[0], L.maxLines[1]);
    if (p.font !== undefined) out.font = oneOf(path + ".font", p.font, FONTS, undefined);
    if (p.weight !== undefined) out.weight = oneOf(path + ".weight", p.weight, WEIGHTS, undefined);
    if (p.size !== undefined) out.size = clamp(path + ".size", p.size, L.textSize[0], L.textSize[1]);
    if (p.strike) out.strike = true;
    for (var key in out) if (out[key] === undefined) delete out[key];
  }

  function leafNode(ui, path) {
    var p = ui.props, v = ui.value, out;
    switch (ui.kind) {
      case "spacer":
        out = { type: "spacer" };
        if (v !== undefined) out.size = clamp(path + ".size", v, 0, L.spacer);
        return out;
      case "text":
        out = { type: "text", value: cleanText(path + ".value", v, L.text) };
        textProps(out, p, path);
        return out;
      case "textclock": {
        var fmt = p.format === undefined ? "hm" : p.format;
        var key = zoneKey(path + ".zone", p.zone);
        var ns = key || "time";
        var parts = String(fmt).split(/(\{[a-z0-9]+\})/).filter(Boolean);
        var value;
        if (CLOCK_FORMATS.indexOf(fmt) >= 0) value = "{{" + ns + "." + fmt + "}}";
        else {
          // A pattern like "{hm} {ampm}" mixes clock fields with plain text.
          value = parts.map(function (s) {
            var m = /^\{([a-z0-9]+)\}$/.exec(s);
            if (m && CLOCK_FORMATS.indexOf(m[1]) >= 0 && !(key && ["hour", "hour12", "minute"].indexOf(m[1]) >= 0)) return "{{" + ns + "." + m[1] + "}}";
            return cleanText(path + ".format", s, L.text);
          }).join("");
          if (value.indexOf("{{") < 0) { warn(path + ".format", "Use hm, hm12, ampm, hour, hour12, minute or a pattern like \"{hm} {ampm}\"."); value = "{{" + ns + ".hm}}"; }
        }
        out = { type: "text", value: value };
        textProps(out, p, path);
        if (out.maxLines === undefined) out.maxLines = 1;
        return out;
      }
      case "icon":
        out = { type: "icon", name: oneOf(path + ".name", v, ICONS, "circle") };
        if (p.size !== undefined) out.size = clamp(path + ".size", p.size, L.icon[0], L.icon[1]);
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "fg");
        return out;
      case "image":
        out = { type: "image", src: /^[a-z][a-z0-9_]{0,15}$/.test(String(v)) ? String(v) : (warn(path + ".src", "Image keys are lowercase ids the host app supplies."), "photo") };
        if (p.fit !== undefined) out.fit = oneOf(path + ".fit", p.fit, ["cover", "contain"], "cover");
        if (p.radius !== undefined) out.radius = clamp(path + ".radius", p.radius, 0, L.radius);
        if (p.pill) out.pill = true;
        if (p.scrim !== undefined) out.scrim = color(path + ".scrim", p.scrim, undefined);
        if (p.blur !== undefined) out.blur = clamp(path + ".blur", p.blur, 0, L.blur);
        if (p.width !== undefined) out.width = clamp(path + ".width", p.width, L.box[0], L.box[1]);
        if (p.height !== undefined) out.height = clamp(path + ".height", p.height, L.box[0], L.box[1]);
        return out;
      case "progress":
        out = { type: "progress", value: fraction(path + ".value", v) };
        if (p.kind !== undefined) out.kind = oneOf(path + ".kind", p.kind, ["bar", "ring", "arc"], "bar");
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "accent");
        if (p.track !== undefined) out.track = color(path + ".track", p.track, "muted");
        if (p.size !== undefined) out.size = clamp(path + ".size", p.size, L.ring[0], L.ring[1]);
        if (p.thickness !== undefined) out.thickness = clamp(path + ".thickness", p.thickness, L.thickness[0], L.thickness[1]);
        if (p.segments !== undefined) out.segments = clamp(path + ".segments", p.segments, 0, L.segments);
        return out;
      case "chart": {
        var vals = Array.isArray(v) ? v.map(function (x) { return num(x) ? Math.max(0, Math.min(1000000, x)) : 0; }) : [];
        if (vals.length > L.chartValues[1]) { warn(path, "At most 32 values; kept the last 32."); vals = vals.slice(vals.length - 32); }
        while (vals.length < 2) vals.push(0);
        out = { type: "chart", values: vals };
        if (p.kind !== undefined) out.kind = oneOf(path + ".kind", p.kind, ["bar", "line", "area"], "bar");
        if (p.max !== undefined && num(p.max) && p.max > 0) out.max = p.max;
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "accent");
        if (p.dim !== undefined) out.dim = color(path + ".dim", p.dim, "muted");
        if (p.track !== undefined) out.track = color(path + ".track", p.track, undefined);
        if (p.highlight !== undefined && p.highlight !== null) out.highlight = clamp(path + ".highlight", p.highlight, 0, vals.length - 1);
        if (p.height !== undefined) out.height = clamp(path + ".height", p.height, L.chartSize[0], L.chartSize[1]);
        if (p.width !== undefined) out.width = clamp(path + ".width", p.width, L.chartSize[0], L.box[1]);
        if (p.gap !== undefined) out.gap = clamp(path + ".gap", p.gap, 0, L.chartGap);
        if (p.radius !== undefined) out.radius = clamp(path + ".radius", p.radius, 0, L.chartRadius);
        if (p.thickness !== undefined) out.thickness = clamp(path + ".thickness", p.thickness, L.line[0], L.line[1]);
        return out;
      }
      case "grid":
      case "board": {
        var rows = clamp(path + ".rows", p.rows === undefined ? 4 : p.rows, 1, L.gridRows);
        var cols = clamp(path + ".cols", p.cols === undefined ? 4 : p.cols, 1, L.gridCols);
        if (rows * cols > L.gridCells) { warn(path, "At most 400 cells."); rows = Math.floor(L.gridCells / cols); }
        out = { type: "grid", rows: rows, cols: cols };
        var cells = rows * cols;
        if (ui.kind === "board") {
          var palette = (Array.isArray(p.colors) ? p.colors : ["accent"]).slice(0, L.palette).map(function (c, i) { return color(path + ".colors[" + i + "]", c, "accent"); });
          if (!palette.length) palette = ["accent"];
          out.colors = palette;
          var src = Array.isArray(p.cells) ? p.cells : [];
          var list = [];
          for (var i = 0; i < Math.min(cells, src.length); i++) {
            var c = Math.round(Number(src[i]) || 0);
            list.push(c < 0 || c > palette.length ? 0 : c);
          }
          while (list.length && list[list.length - 1] === 0) list.pop();
          out.values = list;
        } else if (p.values !== undefined) {
          out.values = (Array.isArray(p.values) ? p.values : []).slice(0, cells).map(function (x) { return num(x) ? Math.max(0, Math.min(1, Math.round(x * 1000) / 1000)) : 0; });
        } else {
          out.progress = fraction(path + ".progress", p.progress === undefined ? 0 : p.progress);
        }
        if (p.cell !== undefined) out.cell = clamp(path + ".cell", p.cell, L.cell[0], L.cell[1]);
        if (p.gap !== undefined) out.gap = clamp(path + ".gap", p.gap, 0, L.cellGap);
        if (p.shape !== undefined) out.shape = oneOf(path + ".shape", p.shape, ["dot", "square"], "dot");
        if (p.color !== undefined && ui.kind === "grid") out.color = color(path + ".color", p.color, "accent");
        if (p.track !== undefined) out.track = color(path + ".track", p.track, "muted");
        return out;
      }
      case "dotmatrix":
        if (p.format !== undefined) {
          // A live clock in dot-matrix digits: hm or hm12, in the device zone or another one.
          var dk = zoneKey(path + ".zone", p.zone);
          out = { type: "dotmatrix", value: "{{" + (dk || "time") + "." + oneOf(path + ".format", p.format, ["hm", "hm12"], "hm") + "}}" };
        } else {
          out = { type: "dotmatrix", value: cleanText(path + ".value", String(v === undefined || v === null ? "" : v).toUpperCase().replace(/[^0-9A-Z :.,'!\-+\/%?#\u00B0]/g, ""), L.dotText) };
        }
        if (p.dot !== undefined) out.dot = clamp(path + ".dot", p.dot, L.dot[0], L.dot[1]);
        if (p.gap !== undefined) out.gap = clamp(path + ".gap", p.gap, 0, L.dotGap);
        if (p.shape !== undefined) out.shape = oneOf(path + ".shape", p.shape, ["dot", "square"], "dot");
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "fg");
        if (p.off !== undefined) out.off = color(path + ".off", p.off, undefined);
        return out;
      case "clock":
        out = { type: "clock" };
        if (p.size !== undefined) out.size = clamp(path + ".size", p.size, L.clock[0], L.clock[1]);
        if (p.face !== undefined) out.face = color(path + ".face", p.face, undefined);
        if (p.hands !== undefined) out.hands = color(path + ".hands", p.hands, "fg");
        if (p.accent !== undefined) out.accent = color(path + ".accent", p.accent, "accent");
        if (p.ticks !== undefined) out.ticks = oneOf(path + ".ticks", p.ticks, ["none", "hours", "minutes"], "hours");
        if (p.tickColor !== undefined) out.tickColor = color(path + ".tickColor", p.tickColor, "muted");
        var zk = zoneKey(path + ".zone", p.zone);
        if (zk) out.zone = zk;
        return out;
      case "divider":
        out = { type: "shape", shape: "line" };
        if (p.fill !== false) out.fill = true;
        if (p.thickness !== undefined) out.size = clamp(path + ".thickness", p.thickness, L.shape[0], L.shape[1]);
        else out.size = 1;
        out.color = color(path + ".color", p.color, "muted");
        if (p.length !== undefined) out.width = clamp(path + ".length", p.length, L.rect[0], L.rect[1]);
        if (p.radius !== undefined) out.radius = clamp(path + ".radius", p.radius, 0, L.radius);
        return out;
      case "dot":
        out = { type: "shape", shape: "dot" };
        if (p.size !== undefined) out.size = clamp(path + ".size", p.size, L.shape[0], L.shape[1]);
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "accent");
        return out;
      case "rect":
        out = { type: "shape", shape: "rect" };
        if (p.width !== undefined) out.width = clamp(path + ".width", p.width, L.rect[0], L.rect[1]);
        if (p.height !== undefined) out.height = clamp(path + ".height", p.height, L.rect[0], L.rect[1]);
        if (p.color !== undefined) out.color = color(path + ".color", p.color, "accent");
        if (p.radius !== undefined) out.radius = clamp(path + ".radius", p.radius, 0, L.radius);
        return out;
    }
    warn(path, "Unknown builder " + ui.kind + ".");
    return { type: "spacer" };
  }

  function lowerTree(rootUi, theme, size) {
    lowering = { count: 0, zones: {}, data: {} };
    var root = lower(rootUi, "root", "$.root", 1);
    if (root.type !== "column" && root.type !== "row" && root.type !== "stack") {
      root = { type: "stack", children: [root] };
    }
    // The widget's own tap is its root's tap.
    var spec = { v: 3, size: size, theme: theme, root: root };
    if (root.tap) { spec.tap = root.tap; delete root.tap; }
    if (Object.keys(lowering.data).length) spec.data = lowering.data;
    var depth = 0;
    (function walk(n, d) { if (d > depth) depth = d; (n.children || []).forEach(function (c) { walk(c, d + 1); }); })(root, 1);
    if (lowering.count > L.nodes) warn("$.root", "The tree has " + lowering.count + " nodes; the limit is " + L.nodes + ". Draw fewer parts, or use Grid, Board or Chart for many cells.");
    if (depth > L.depth) warn("$.root", "The tree is " + depth + " levels deep; the limit is " + L.depth + ".");
    return spec;
  }

  // ------------------------------------------------------------------------------------------
  // Params: what the user can change in the editor, without code.

  var Param = {
    text: function (d, o) { return mk("text", d === undefined ? "" : String(d), o); },
    color: function (d, o) { return mk("color", d === undefined ? "#FF4D2E" : d, o); },
    toggle: function (d, o) { return mk("toggle", !!d, o); },
    number: function (d, o) { return mk("number", d === undefined ? 0 : Number(d), o); },
    choice: function (d, options, o) { var p = mk("choice", d, o); p.options = options; return p; },
    date: function (d, o) { return mk("date", d === undefined ? "" : String(d), o); },
    zone: function (d, o) { return mk("zone", d === undefined ? "" : String(d), o); },
    icon: function (d, o) { return mk("icon", d === undefined ? "star" : String(d), o); },
    // A key or token the person types in. Hosts keep it on the phone: it is never published,
    // shared, sent to an AI or drawn on screen. Its default is always empty.
    secret: function (d, o) { var p = mk("text", "", o); p.secret = true; if (d !== undefined && d !== "") p.__secretDefault = true; return p; },
    // An https address the person types in, like their own API. fetch may reach its host.
    url: function (d, o) { var p = mk("text", d === undefined ? "" : String(d), o); p.format = "url"; return p; },
  };
  function mk(type, d, o) { var p = { __param: true, type: type, "default": d }; o = o || {}; for (var k in o) p[k] = o[k]; return p; }

  var PARAM_KEY = /^[a-zA-Z][a-zA-Z0-9_]{0,23}$/;

  var schemaCache = null, schemaFor = null;
  function paramSchema() {
    if (schemaCache && schemaFor === warnings && warnings !== null) return schemaCache;
    var out = [];
    var ps = def && isObj(def.params) ? def.params : {};
    Object.keys(ps).slice(0, 24).forEach(function (key) {
      var p = ps[key];
      if (!PARAM_KEY.test(key) || !p || !p.__param) { warn("params." + key, "Params use Param.text, Param.color, Param.toggle, Param.number, Param.choice, Param.date, Param.zone, Param.icon, Param.secret or Param.url."); return; }
      var s = { key: key, type: p.type, label: cleanText("params." + key + ".label", p.label || key, L.label), "default": p["default"] };
      if (p.help) s.help = cleanText("params." + key + ".help", p.help, L.text);
      if (p.type === "text") {
        var long = p.secret || p.format === "url";
        var cap = long ? L.longText : L.text;
        s.max = Math.min(cap, Math.max(1, Math.round(p.max || (long ? cap : 40))));
        if (p.secret) {
          s.secret = true;
          s["default"] = "";
          if (p.__secretDefault) warn("params." + key, "A secret's default is always empty, so no key ships inside a widget.");
        } else if (p.format === "url") {
          s.format = "url";
          if (s["default"] !== "" && !urlHost(s["default"])) { warn("params." + key, "Addresses are https with a domain name, like https://api.example.com/v1 (got " + JSON.stringify(s["default"]) + ")."); s["default"] = ""; }
        }
      }
      if (p.type === "number") { s.min = num(p.min) ? p.min : 0; s.max = num(p.max) ? p.max : 100; s.step = num(p.step) && p.step > 0 ? p.step : 1; }
      if (p.type === "choice") {
        var opts = (Array.isArray(p.options) ? p.options : []).slice(0, 12).map(function (o) {
          return isObj(o) ? { value: String(o.value), label: cleanText("params." + key, o.label || o.value, L.label) } : { value: String(o), label: cleanText("params." + key, o, L.label) };
        });
        s.options = opts;
        if (!opts.some(function (o) { return o.value === String(s["default"]); }) && opts.length) s["default"] = opts[0].value;
      }
      if (p.type === "color") s["default"] = color("params." + key, p["default"], "#FF4D2E");
      out.push(s);
    });
    schemaCache = out; schemaFor = warnings;
    return out;
  }

  /** The user's values merged over the defaults, each checked against its param. */
  function resolveParams(values) {
    var out = {};
    var v = isObj(values) ? values : {};
    paramSchema().forEach(function (s) {
      var x = v[s.key];
      var d = s["default"];
      switch (s.type) {
        case "text":
          if (s.format === "url") out[s.key] = typeof x === "string" && (x === "" || (x.length <= s.max && urlHost(x))) ? x : d;
          else out[s.key] = typeof x === "string" ? x.slice(0, s.max) : d;
          break;
        case "color": out[s.key] = typeof x === "string" && (HEX.test(x) || TOKENS.indexOf(x) >= 0) ? x : d; break;
        case "toggle": out[s.key] = typeof x === "boolean" ? x : !!d; break;
        case "number": out[s.key] = num(x) ? Math.min(s.max, Math.max(s.min, x)) : d; break;
        case "choice": out[s.key] = typeof x === "string" && s.options.some(function (o) { return o.value === x; }) ? x : d; break;
        case "date": out[s.key] = typeof x === "string" && /^\d{4}-\d{2}-\d{2}$/.test(x) ? x : d; break;
        case "zone": out[s.key] = typeof x === "string" && /^[A-Za-z_]+(\/[A-Za-z0-9_+\-]+){0,2}$/.test(x) ? x : d; break;
        case "icon": out[s.key] = typeof x === "string" && ICONS.indexOf(x) >= 0 ? x : d; break;
        default: out[s.key] = d;
      }
    });
    return out;
  }

  /** The lower-case host of an https address with a domain name, or null. No IPs, no local names. */
  function urlHost(u) {
    var m = /^https:\/\/([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+)(:443)?([\/?#]|$)/.exec(String(u));
    if (!m) return null;
    var h = m[1].toLowerCase();
    var last = h.slice(h.lastIndexOf(".") + 1);
    if (!/[a-z]/.test(last) || /(^|\.)(localhost|local|internal|lan|home\.arpa)$/.test(h) || h.length > 80) return null;
    return h;
  }

  /** The hosts listed in hosts, checked. */
  function listedHosts(quiet) {
    return Array.isArray(def.hosts) ? def.hosts.filter(function (h) {
      if (typeof h === "string" && /^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$/.test(h) && h.length <= 80) return true;
      if (!quiet) warn("hosts", "Hosts are plain domain names like api.example.com (got " + JSON.stringify(h) + ").");
      return false;
    }).slice(0, 4) : [];
  }

  /** The host of a literal api.url, when the widget's api is an object with one. */
  function apiLiteralHost() {
    if (!def || !isObj(def.api) || typeof def.api.url !== "string") return null;
    var u = def.api.url;
    var m = /^https:\/\/([^\/?#]*)/.exec(u);
    if (!m || m[1].indexOf("{") >= 0) return null;
    return urlHost(u);
  }

  /** Every host fetch may reach in this call: listed hosts, the api's own host and Param.url hosts. */
  function allowedHosts(params) {
    var out = listedHosts(true).slice();
    var a = apiLiteralHost();
    if (a && out.indexOf(a) < 0) out.push(a);
    paramSchema().forEach(function (s) {
      if (s.format !== "url") return;
      var h = urlHost(params && typeof params[s.key] === "string" ? params[s.key] : s["default"]);
      if (h && out.indexOf(h) < 0) out.push(h);
    });
    return out;
  }

  /**
   * A value from JSON by path: pick(json, "data.items[0].name"). "[*]" or ".*" takes every item,
   * a negative index counts from the end, and "| sum", "| count", "| first", "| last", "| min",
   * "| max" or "| avg" combine a list. Missing values give the fallback.
   */
  function pick(value, path, fallback) {
    if (path === undefined || path === null) return value === undefined ? fallback : value;
    var text = String(path);
    var op = null;
    var bar = text.lastIndexOf("|");
    if (bar >= 0) { op = text.slice(bar + 1).trim().toLowerCase(); text = text.slice(0, bar); }
    text = text.trim().replace(/^\$\.?/, "");
    var parts = [];
    var re = /([^.[\]\s]+)|\[\s*(-?\d+|\*|"[^"]*"|'[^']*')\s*\]/g;
    var m;
    while ((m = re.exec(text))) {
      if (m[1] !== undefined) parts.push(m[1]);
      else parts.push(/^["']/.test(m[2]) ? m[2].slice(1, -1) : m[2]);
    }
    var cur = [value];
    var many = false;
    parts.forEach(function (part) {
      var next = [];
      cur.forEach(function (x) {
        if (x === null || x === undefined) return;
        if (part === "*") {
          many = true;
          if (Array.isArray(x)) next.push.apply(next, x);
          else if (isObj(x)) Object.keys(x).forEach(function (k) { next.push(x[k]); });
        } else if (Array.isArray(x) && /^-?\d+$/.test(part)) {
          var i = +part;
          if (i < 0) i += x.length;
          next.push(x[i]);
        } else if (part === "length" && (Array.isArray(x) || typeof x === "string")) {
          next.push(x.length);
        } else if (typeof x === "object" && Object.prototype.hasOwnProperty.call(x, part)) {
          next.push(x[part]);
        } else {
          next.push(undefined);
        }
      });
      cur = many ? next.filter(function (x) { return x !== undefined; }) : next;
    });
    var out = many ? cur : cur[0];
    if (op) {
      var list = Array.isArray(out) ? out : out === undefined || out === null ? [] : [out];
      var nums = list.map(function (x) { return typeof x === "string" && x.trim() !== "" && isFinite(+x) ? +x : x; }).filter(num);
      switch (op) {
        case "sum": out = nums.reduce(function (a, b) { return a + b; }, 0); break;
        case "count": out = list.length; break;
        case "first": out = list[0]; break;
        case "last": out = list[list.length - 1]; break;
        case "min": out = nums.length ? Math.min.apply(null, nums) : undefined; break;
        case "max": out = nums.length ? Math.max.apply(null, nums) : undefined; break;
        case "avg": out = nums.length ? nums.reduce(function (a, b) { return a + b; }, 0) / nums.length : undefined; break;
        case "number": out = typeof out === "string" && out.trim() !== "" && isFinite(+out) ? +out : out; break;
        default: warn("pick", "Unknown combine " + JSON.stringify(op) + "; use sum, count, first, last, min, max, avg or number.");
      }
    }
    return out === undefined || out === null ? (fallback === undefined ? out : fallback) : out;
  }

  // ------------------------------------------------------------------------------------------
  // Dates, without Intl: the host gives date parts for a zone, the rest is calendar math.

  var NAMES = {
    en: {
      weekday: ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"],
      month: ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"],
    },
    ml: {
      weekday: ["തിങ്കൾ", "ചൊവ്വ", "ബുധൻ", "വ്യാഴം", "വെള്ളി", "ശനി", "ഞായർ"],
      month: ["ജനുവരി", "ഫെബ്രുവരി", "മാർച്ച്", "ഏപ്രിൽ", "മേയ്", "ജൂൺ", "ജൂലൈ", "ഓഗസ്റ്റ്", "സെപ്റ്റംബർ", "ഒക്ടോബർ", "നവംബർ", "ഡിസംബർ"],
    },
    hi: {
      weekday: ["सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार"],
      month: ["जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"],
    },
    ta: {
      weekday: ["திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"],
      month: ["ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"],
    },
  };

  function pad2(n) { n = Math.floor(Math.abs(n)); return n < 10 ? "0" + n : String(n); }

  /** 1234567.8 -> "1,234,568"; formatNumber(x, 2) keeps two decimals. No Intl needed. */
  function formatNumber(n, decimals) {
    var d = decimals === undefined ? 0 : Math.max(0, Math.min(6, Math.round(decimals)));
    if (typeof n !== "number" || !isFinite(n)) return "--";
    var s = Math.abs(n).toFixed(d);
    var parts = s.split(".");
    parts[0] = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ",");
    return (n < 0 ? "-" : "") + parts.join(".");
  }
  function dayNumber(y, m, d) { return Math.floor(Date.UTC(y, m - 1, d) / 86400000); }
  function parseDate(s) {
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(s || ""));
    if (!m) return null;
    var y = +m[1], mo = +m[2], d = +m[3];
    var t = new Date(Date.UTC(y, mo - 1, d));
    if (t.getUTCFullYear() !== y || t.getUTCMonth() !== mo - 1 || t.getUTCDate() !== d) return null;
    return { year: y, month: mo, day: d };
  }

  function makeTime(parts, lang) {
    var names = NAMES[lang] || NAMES.en;
    var y = parts.year, mo = parts.month, d = parts.day;
    var leap = (y % 4 === 0 && y % 100 !== 0) || y % 400 === 0;
    var daysInMonth = new Date(Date.UTC(y, mo, 0)).getUTCDate();
    var dayOfYear = dayNumber(y, mo, d) - dayNumber(y, 1, 1) + 1;
    var minuteOfDay = parts.hour * 60 + parts.minute;
    return {
      year: y, month: mo, day: d, hour: parts.hour, minute: parts.minute, second: parts.second,
      weekday: parts.weekday, // 1 = Monday ... 7 = Sunday
      hour12: parts.hour % 12 === 0 ? 12 : parts.hour % 12, pm: parts.hour >= 12,
      hm: pad2(parts.hour) + ":" + pad2(parts.minute),
      weekdayName: names.weekday[parts.weekday - 1], weekdayShort: NAMES.en.weekday[parts.weekday - 1].slice(0, 3),
      monthName: names.month[mo - 1], monthShort: NAMES.en.month[mo - 1].slice(0, 3),
      dayOfYear: dayOfYear, daysInMonth: daysInMonth, daysInYear: leap ? 366 : 365,
      yearProgress: (dayOfYear - 1 + minuteOfDay / 1440) / (leap ? 366 : 365),
      monthProgress: (d - 1 + minuteOfDay / 1440) / daysInMonth,
      dayProgress: minuteOfDay / 1440,
      offset: parts.offset, // minutes east of UTC
      date: y + "-" + pad2(mo) + "-" + pad2(d),
    };
  }

  function hostParts(ms, zone) {
    try { return JSON.parse(G.__host.dateParts(ms, zone || "")); } catch (e) { return null; }
  }

  function utcParts(ms) {
    var t = new Date(ms);
    var wd = t.getUTCDay();
    return { year: t.getUTCFullYear(), month: t.getUTCMonth() + 1, day: t.getUTCDate(), hour: t.getUTCHours(), minute: t.getUTCMinutes(), second: t.getUTCSeconds(), weekday: wd === 0 ? 7 : wd, offset: 0 };
  }

  // ------------------------------------------------------------------------------------------
  // Context

  var def = null;
  var currentParams = null; // params of the running call, for the hosts fetch may reach

  function buildCtx(input) {
    var size = SIZES.indexOf(input.size) >= 0 ? input.size : "small";
    var dp = SIZE_DP[size];
    var lang = typeof input.lang === "string" ? input.lang : "en";
    var now = num(input.now) ? input.now : Date.now();
    var zone = typeof input.zone === "string" ? input.zone : "";
    var parts = hostParts(now, zone) || utcParts(now);
    var system = isObj(input.system) ? input.system : {};
    var ctx = {
      size: size,
      width: num(input.width) ? input.width : dp[0],
      height: num(input.height) ? input.height : dp[1],
      now: now,
      zone: zone,
      lang: lang,
      locale: typeof input.locale === "string" ? input.locale : "en",
      dark: !!input.dark,
      fontScale: num(input.fontScale) ? input.fontScale : 1,
      platform: typeof input.platform === "string" ? input.platform : "unknown",
      inApp: !!input.inApp,
      params: (currentParams = resolveParams(input.params)),
      state: input.state !== undefined && input.state !== null ? input.state : clone(def && def.initialState !== undefined ? def.initialState : {}),
      system: system,
      battery: system.battery || null,
      weather: input.weather || null,
      quote: input.quote || null,
      loadError: input.loadError || null,
      api: null,
      time: makeTime(parts, lang),
      names: NAMES[lang] || NAMES.en,
    };
    ctx.at = function (ms, z) { return makeTime(hostParts(ms, z === undefined ? zone : z) || utcParts(ms), lang); };
    ctx.daysUntil = function (date) {
      var t = parseDate(date);
      if (!t) return 0;
      return dayNumber(t.year, t.month, t.day) - dayNumber(ctx.time.year, ctx.time.month, ctx.time.day);
    };
    ctx.daysSince = function (date) { return -ctx.daysUntil(date); };
    ctx.api = apiView(isObj(ctx.state) && isObj(ctx.state.__api) ? ctx.state.__api : null);
    secretValues = paramSchema().filter(function (s) { return s.secret; })
      .map(function (s) { return ctx.params[s.key]; })
      .filter(function (v) { return typeof v === "string" && v.length >= 4; });
    ctx.nextDate = function (monthDay) {
      // "12-25" -> days until the next 25 December (0 on the day).
      var m = /^(\d{2})-(\d{2})$/.exec(String(monthDay || ""));
      if (!m) return 0;
      var y = ctx.time.year;
      var days = dayNumber(y, +m[1], +m[2]) - dayNumber(y, ctx.time.month, ctx.time.day);
      if (days < 0) days = dayNumber(y + 1, +m[1], +m[2]) - dayNumber(y, ctx.time.month, ctx.time.day);
      return days;
    };
    return ctx;
  }

  function clone(x) { return x === undefined ? undefined : JSON.parse(JSON.stringify(x)); }

  function themeFor(ctx) {
    var t = typeof def.theme === "function" ? def.theme(ctx) : def.theme;
    t = isObj(t) ? t : {};
    var out = {};
    ["bg", "fg", "accent", "muted"].forEach(function (k) {
      if (t[k] !== undefined) {
        var c = color("theme." + k, t[k], undefined);
        if (c && TOKENS.indexOf(c) < 0) out[k] = c;
        else if (c) warn("theme." + k, "Theme colours must be hex.");
      }
    });
    if (t.font !== undefined) out.font = oneOf("theme.font", t.font, FONTS, "sans");
    if (t.radius !== undefined) out.radius = clamp("theme.radius", t.radius, 0, L.radius);
    if (t.pill) out.pill = true;
    return out;
  }

  // ------------------------------------------------------------------------------------------
  // widget() and the entry points

  function widget(d) {
    if (!isObj(d)) throw new Error("widget() takes an object with at least render(ctx).");
    if (typeof d.render !== "function") throw new Error("widget() needs render(ctx).");
    def = d;
  }

  function need() { if (!def) throw new Error("The script never called widget({ ... })."); }

  function inspect() {
    need();
    warnings = [];
    secretValues = [];
    var sizes = Array.isArray(def.sizes) ? def.sizes.filter(function (s) { return SIZES.indexOf(s) >= 0; }) : [];
    if (!sizes.length) sizes = SIZES.slice();
    var uses = Array.isArray(def.uses) ? def.uses.filter(function (u) {
      if (CAPABILITIES.indexOf(u) >= 0) return true;
      warn("uses", "Unknown capability " + JSON.stringify(u) + "; use " + CAPABILITIES.join(", ") + ".");
      return false;
    }) : [];
    var hosts = listedHosts(false);
    var apiHost = apiLiteralHost();
    if (apiHost && hosts.indexOf(apiHost) < 0) hosts.push(apiHost);
    var hasApi = def.api !== undefined && def.api !== null;
    if (hasApi && !isObj(def.api) && typeof def.api !== "function") { warn("api", "api is an object like { url, method, headers, body, pick }, or a function of ctx that returns one."); hasApi = false; }
    var apiInfo = hasApi ? inspectApi() : undefined;
    var info = {
      runtime: RUNTIME_VERSION,
      name: cleanText("name", def.name || "Widget", L.label),
      description: def.description ? cleanText("description", def.description, L.text) : undefined,
      sizes: sizes,
      params: paramSchema(),
      uses: uses,
      hosts: hosts,
      api: apiInfo,
      refresh: num(def.refresh) ? Math.max(15, Math.min(1440, Math.round(def.refresh))) : (typeof def.load === "function" || hasApi ? 60 : 0),
      tick: num(def.tick) ? Math.max(100, Math.min(5000, Math.round(def.tick))) : 0,
      actions: isObj(def.actions) ? Object.keys(def.actions).filter(function (k) { return typeof def.actions[k] === "function" && L.actionName.test(k); }) : [],
      hasLoad: typeof def.load === "function" || hasApi,
      hasApi: hasApi,
      hasTimeline: typeof def.timeline === "function",
      initialState: def.initialState === undefined ? {} : clone(def.initialState),
      warnings: warnings,
    };
    warnings = null;
    return JSON.stringify(info);
  }

  function readInput() { return JSON.parse(G.__host.input()); }

  function result(extra, ctx) {
    extra.warnings = warnings;
    if (ctx) {
      var s = JSON.stringify(ctx.state === undefined ? {} : ctx.state);
      if (s.length > L.state) throw new Error("State is " + s.length + " characters; the limit is " + L.state + ".");
      extra.state = JSON.parse(s);
    }
    warnings = null;
    return JSON.stringify(extra);
  }

  function render() {
    need();
    warnings = [];
    var input = readInput();
    var ctx = buildCtx(input);
    var tree = def.render(ctx);
    var spec = lowerTree(tree, themeFor(ctx), ctx.size);
    return result({ spec: spec });
  }

  async function runAction() {
    need();
    warnings = [];
    var input = readInput();
    var ctx = buildCtx(input);
    var name = String(input.action || "");
    var fn = def.actions && def.actions[name];
    if (typeof fn !== "function") throw new Error("No action named " + name + ".");
    var args = input.args;
    if (typeof args === "string") { try { args = JSON.parse(args); } catch (e) { args = {}; } }
    var before = isObj(ctx.state) ? ctx.state.__api : undefined;
    var r = await fn(ctx, isObj(args) ? args : {});
    if (r !== undefined && isObj(r) && r.state !== undefined) ctx.state = r.state;
    // The last API response belongs to the host's refresh, not to the action: keep it.
    if (before !== undefined && isObj(ctx.state) && ctx.state.__api === undefined) ctx.state.__api = before;
    return result({}, ctx);
  }

  async function load() {
    need();
    warnings = [];
    var input = readInput();
    var ctx = buildCtx(input);
    if (def.api !== undefined && def.api !== null) await runApi(ctx);
    if (typeof def.load === "function") await def.load(ctx);
    return result({}, ctx);
  }

  function timeline() {
    need();
    warnings = [];
    var input = readInput();
    var ctx = buildCtx(input);
    var times = [];
    if (typeof def.timeline === "function") {
      var r = def.timeline(ctx);
      (Array.isArray(r) ? r : []).forEach(function (t) {
        var at = num(t) ? t : isObj(t) && num(t.at) ? t.at : null;
        if (at !== null && at > ctx.now && at <= ctx.now + 86400000 * 2) times.push(Math.round(at));
      });
    }
    times.sort(function (a, b) { return a - b; });
    return result({ times: times.slice(0, L.timeline) });
  }

  // fetch, only to the hosts the widget may reach. The host enforces the same list.
  async function fetchJs(url, options) {
    need();
    if (typeof G.__host.fetch !== "function") throw new Error("This host has no network for widgets.");
    var u = String(url);
    var o = isObj(options) ? options : {};
    var method = String(o.method || "GET").toUpperCase();
    if (METHODS.indexOf(method) < 0) throw new Error("fetch can GET or POST (got " + method + ").");
    var headers = {};
    if (isObj(o.headers)) Object.keys(o.headers).forEach(function (k) { if (o.headers[k] !== undefined && o.headers[k] !== null) headers[k] = String(o.headers[k]); });
    var body = o.body;
    if (body !== undefined && body !== null) {
      if (method === "GET") throw new Error("A GET request has no body; use method: \"POST\".");
      if (typeof body !== "string") {
        body = JSON.stringify(body);
        if (!Object.keys(headers).some(function (k) { return k.toLowerCase() === "content-type"; })) headers["Content-Type"] = "application/json";
      }
      if (body.length > L.fetchBody) throw new Error("A request body is at most " + L.fetchBody + " characters (got " + body.length + ").");
    } else {
      body = undefined;
    }
    var host = urlHost(u);
    var hosts = allowedHosts(currentParams);
    if (!host || hosts.indexOf(host) < 0) throw new Error("fetch is limited to https on the widget's hosts: " + (hosts.join(", ") || "none"));
    var opts = { method: method, headers: headers };
    if (body !== undefined) opts.body = body;
    var raw = await G.__host.fetch(u, JSON.stringify(opts));
    var r = JSON.parse(raw);
    if (r.error) throw new Error(r.error);
    return {
      status: r.status, ok: r.status >= 200 && r.status < 300,
      text: function () { return Promise.resolve(r.body); },
      json: function () { return Promise.resolve(JSON.parse(r.body)); },
    };
  }

  // ------------------------------------------------------------------------------------------
  // api: a request the widget describes, run on every refresh before load(). Its response, cut
  // down by pick, is kept with the widget, so a refresh that fails still shows the last data.

  /** Strings with {name} filled from params and the built-in times. In a URL, values are encoded. */
  function fillIn(v, vars, forUrl) {
    return String(v).replace(/\{([A-Za-z][A-Za-z0-9_]{0,23})\}/g, function (m, k) {
      if (!Object.prototype.hasOwnProperty.call(vars.values, k)) return m;
      var x = vars.values[k];
      return forUrl && !vars.raw[k] ? encodeURIComponent(String(x)) : String(x);
    });
  }

  function fillDeep(v, vars) {
    if (typeof v === "string") return fillIn(v, vars, false);
    if (Array.isArray(v)) return v.map(function (x) { return fillDeep(x, vars); });
    if (isObj(v)) { var o = {}; Object.keys(v).forEach(function (k) { o[k] = fillDeep(v[k], vars); }); return o; }
    return v;
  }

  function iso(ms) { return new Date(ms).toISOString().replace(/\.\d{3}Z$/, "Z"); }

  /** What {name} can stand for: each param, plus now, today and the starts of the UTC day and month. */
  function apiVars(ctx) {
    var d = new Date(ctx.now);
    var day = Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate());
    var month = Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), 1);
    var values = {
      now: iso(ctx.now), nowUnix: Math.floor(ctx.now / 1000), today: ctx.time.date,
      dayStart: iso(day), dayStartUnix: day / 1000,
      weekStart: iso(day - 6 * 86400000), weekStartUnix: day / 1000 - 6 * 86400,
      monthStart: iso(month), monthStartUnix: month / 1000,
    };
    var raw = {};
    paramSchema().forEach(function (s) {
      values[s.key] = ctx.params[s.key];
      if (s.format === "url") raw[s.key] = true;
    });
    return { values: values, raw: raw };
  }

  function apiConfig(ctx) {
    var cfg = typeof def.api === "function" ? def.api(ctx) : def.api;
    return isObj(cfg) ? cfg : null;
  }

  function inspectApi() {
    var out = { method: "GET", host: apiLiteralHost(), picks: [] };
    if (typeof def.api === "function") { out.dynamic = true; return out; }
    var cfg = def.api;
    out.method = METHODS.indexOf(String(cfg.method || "GET").toUpperCase()) >= 0 ? String(cfg.method || "GET").toUpperCase() : "GET";
    if (typeof cfg.url !== "string" || !cfg.url) warn("api.url", "api needs a url, like \"https://api.example.com/v1/stats\" or \"{apiUrl}\" from a Param.url.");
    else {
      var lead = /^\{([A-Za-z][A-Za-z0-9_]{0,23})\}/.exec(cfg.url);
      if (lead) {
        var p = isObj(def.params) ? def.params[lead[1]] : null;
        if (p && p.__param && p.format === "url") out.urlParam = lead[1];
        else warn("api.url", "An address that starts with {" + lead[1] + "} needs " + lead[1] + " to be a Param.url.");
      } else if (!out.host) {
        warn("api.url", "api.url must be an https address with a domain name (got " + JSON.stringify(cfg.url.slice(0, 80)) + ").");
      }
    }
    if (isObj(cfg.pick)) out.picks = Object.keys(cfg.pick).slice(0, L.picks);
    return out;
  }

  function apiView(rec) {
    var r = isObj(rec) ? rec : null;
    var view = {
      ok: !!(r && r.ok),
      loading: !r,
      status: r ? r.status || 0 : 0,
      at: r ? r.at || 0 : 0,
      error: r ? r.error || null : null,
      data: r && r.data !== undefined ? r.data : null,
    };
    view.stale = !!(r && !r.ok && r.at);
    view.get = function (path, fallback) { return pick(view.data, path, fallback); };
    return view;
  }

  function httpMessage(status, text) {
    var detail = "";
    try {
      var j = JSON.parse(text);
      var e = isObj(j) ? j.error : null;
      detail = typeof e === "string" ? e : isObj(e) && typeof e.message === "string" ? e.message : isObj(j) && typeof j.message === "string" ? j.message : "";
    } catch (x) { detail = ""; }
    var name = { 400: "Bad request", 401: "The key was not accepted", 403: "Not allowed", 404: "Not found", 429: "Too many requests" }[status] || (status >= 500 ? "The API had a problem" : "HTTP " + status);
    return name + " (" + status + ")" + (detail ? ": " + String(detail).slice(0, 120) : "");
  }

  async function runApi(ctx) {
    var prev = isObj(ctx.state) && isObj(ctx.state.__api) ? ctx.state.__api : null;
    var rec = { ok: false, status: 0, at: prev ? prev.at || 0 : 0, error: null, data: prev && prev.data !== undefined ? prev.data : null };
    try {
      var cfg = apiConfig(ctx);
      if (!cfg) throw new Error("api returned no request.");
      var vars = apiVars(ctx);
      var missing = paramSchema().filter(function (s) {
        return (s.secret || s.format === "url") && ctx.params[s.key] === "" && JSON.stringify(cfg).indexOf("{" + s.key + "}") >= 0;
      });
      if (missing.length) throw new Error("Fill in " + missing.map(function (s) { return s.label; }).join(" and ") + " in the widget's settings.");
      var url = fillIn(cfg.url || "", vars, true);
      if (!url) throw new Error("Set the API address in the widget's settings.");
      if (isObj(cfg.query)) {
        var q = Object.keys(cfg.query).filter(function (k) { return cfg.query[k] !== undefined && cfg.query[k] !== null; }).map(function (k) {
          return encodeURIComponent(k) + "=" + encodeURIComponent(fillIn(cfg.query[k], vars, false));
        });
        if (q.length) url += (url.indexOf("?") >= 0 ? "&" : "?") + q.join("&");
      }
      var r = await fetchJs(url, {
        method: cfg.method || "GET",
        headers: isObj(cfg.headers) ? fillDeep(cfg.headers, vars) : {},
        body: cfg.body === undefined || cfg.body === null ? undefined : fillDeep(cfg.body, vars),
      });
      rec.status = r.status;
      var text = await r.text();
      if (!r.ok) throw new Error(httpMessage(r.status, text));
      var data;
      try { data = JSON.parse(text); } catch (e) { data = String(text).slice(0, 2000); }
      if (isObj(cfg.pick)) {
        var picked = {};
        Object.keys(cfg.pick).slice(0, L.picks).forEach(function (k) { var v = pick(data, cfg.pick[k]); picked[k] = v === undefined ? null : v; });
        data = picked;
      } else if (typeof cfg.pick === "string") {
        data = pick(data, cfg.pick, null);
      }
      var size = JSON.stringify(data === undefined ? null : data).length;
      if (size > L.apiData) throw new Error("The response is " + Math.ceil(size / 1024) + " KB; pick the fields you need with api.pick (at most " + L.apiData / 1024 + " KB is kept).");
      rec.ok = true;
      rec.data = data === undefined ? null : data;
      rec.at = ctx.now;
    } catch (e) {
      rec.error = cleanText("api", e && e.message ? e.message : String(e), L.text);
    }
    if (ctx.state === undefined || ctx.state === null) ctx.state = {};
    if (isObj(ctx.state)) ctx.state.__api = rec;
    else warn("initialState", "A widget with api needs its state to be an object, so the last response can be kept.");
    ctx.api = apiView(rec);
  }

  var consoleShim = {
    log: function () { try { G.__host.log(Array.prototype.slice.call(arguments).map(String).join(" ")); } catch (e) { /* no log */ } },
  };
  consoleShim.warn = consoleShim.log; consoleShim.error = consoleShim.log; consoleShim.info = consoleShim.log;

  // The widget-facing API.
  var api = {
    widget: widget, Modifier: Modifier, Gradient: Gradient, Param: Param,
    Column: Column, Row: Row, Box: Box, Card: Card, Spacer: Spacer, Text: Text, Icon: Icon, Image: Image,
    Progress: Progress, ProgressBar: ProgressBar, ProgressRing: ProgressRing, ProgressArc: ProgressArc,
    Chart: Chart, Grid: Grid, Board: Board, DotMatrix: DotMatrix, AnalogClock: AnalogClock, TextClock: TextClock,
    Divider: Divider, Dot: Dot, Rect: Rect, Button: Button, IconButton: IconButton,
    action: action, openApp: openApp, sheet: sheet, openWidget: openWidget, noTap: noTap,
    pad2: pad2, formatNumber: formatNumber, Names: NAMES, fetch: fetchJs, console: consoleShim, pick: pick,
  };
  Object.keys(api).forEach(function (k) { G[k] = api[k]; });

  G.__dotwidget = Object.freeze({
    version: RUNTIME_VERSION,
    inspect: inspect,
    render: render,
    action: runAction,
    load: load,
    timeline: timeline,
    icons: ICONS.slice(),
    capabilities: CAPABILITIES.slice(),
  });
  // The engine was called DotSpec before. Widget code written then may still read __dotspec.
  G.__dotspec = G.__dotwidget;
})(globalThis);
