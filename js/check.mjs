#!/usr/bin/env node
// Checks a DotWidget widget the way a host runs it: every size, light and dark, larger text, days
// and weeks ahead, every tap it shows, game ticks, load and timeline. Prints problems and exits 1
// if a call fails. The native libraries' tests also validate every tree they produce.
//
//   node js/check.mjs samples/battery-ring.js [more.js ...]
import { readFileSync } from "node:fs";
import { loadWidget, SAMPLE_SYSTEM, SAMPLE_WEATHER, SAMPLE_QUOTE } from "./host-node.mjs";

const BASE = Date.UTC(2026, 11, 20, 9, 30); // a fixed morning, so runs repeat
const DAY = 86400000;

function walk(node, visit, depth = 1) {
  visit(node, depth);
  (node.children || []).forEach((c) => walk(c, visit, depth + 1));
}

function taps(spec) {
  const out = [];
  if (spec.tap) out.push(spec.tap);
  walk(spec.root, (n) => n.tap && out.push(n.tap));
  return out.filter((t) => t.do === "action");
}

export async function checkWidget(source, { fetchImpl, ticks = 40 } = {}) {
  const problems = [];
  const warnings = new Map();
  const note = (where, list) => (list || []).forEach((w) => warnings.set(`${w.path}: ${w.message}`, where));
  let w;
  try {
    w = loadWidget(source, { fetchImpl: fetchImpl || (async () => ({ status: 200, body: "{}" })) });
  } catch (e) {
    return { info: null, problems: [`The script failed to load: ${e.message}`], warnings: [], renders: 0 };
  }
  let info;
  try {
    info = w.inspect();
    note("inspect", info.warnings);
  } catch (e) {
    return { info: null, problems: [`inspect failed: ${e.message}`], warnings: [], renders: 0 };
  }
  const base = (size, extra = {}) => ({
    size, now: BASE, zone: "Asia/Kolkata", lang: "en", system: SAMPLE_SYSTEM, weather: SAMPLE_WEATHER,
    quote: SAMPLE_QUOTE, params: {}, ...extra,
  });
  let renders = 0;
  const render = (where, input) => {
    try {
      const r = w.render(input);
      renders++;
      note(where, r.warnings);
      let count = 0;
      walk(r.spec.root, () => count++);
      return r.spec;
    } catch (e) {
      problems.push(`${where}: render failed: ${e.message}`);
      return null;
    }
  };

  let state = info.initialState;
  if (info.hasLoad) {
    try {
      const r = await w.load(base(info.sizes[0], { state }));
      note("load", r.warnings);
      state = r.state;
    } catch (e) {
      problems.push(`load failed: ${e.message}`);
    }
  }

  for (const size of info.sizes) {
    for (const dark of [false, true]) {
      for (const fontScale of [1, 1.3]) {
        for (const days of [0, 1, 15, 45]) {
          render(`${size}${dark ? " dark" : ""} x${fontScale} +${days}d`, base(size, { dark, fontScale, now: BASE + days * DAY, state }));
        }
      }
    }
    // Every tap the widget shows, then the widget again.
    let s = state;
    const seen = new Set();
    for (let round = 0; round < 3; round++) {
      const spec = render(`${size} taps`, base(size, { state: s }));
      if (!spec) break;
      for (const t of taps(spec)) {
        const key = t.name + (t.args || "");
        if (seen.has(key)) continue;
        seen.add(key);
        try {
          const r = await w.action(base(size, { state: s, action: t.name, args: t.args || "{}" }));
          note(`action ${t.name}`, r.warnings);
          s = r.state;
        } catch (e) {
          problems.push(`${size}: action ${t.name} ${t.args || ""} failed: ${e.message}`);
        }
      }
    }
    if (info.tick && info.actions.includes("tick")) {
      for (let i = 0; i < ticks; i++) {
        try {
          s = (await w.action(base(size, { state: s, action: "tick", inApp: true }))).state;
        } catch (e) {
          problems.push(`${size}: tick ${i} failed: ${e.message}`);
          break;
        }
      }
      render(`${size} after ${ticks} ticks`, base(size, { state: s, inApp: true }));
    }
  }
  if (info.hasTimeline) {
    try {
      const r = w.timeline(base(info.sizes[0], { state }));
      note("timeline", r.warnings);
    } catch (e) {
      problems.push(`timeline failed: ${e.message}`);
    }
  }
  return { info, problems, warnings: [...warnings.keys()], renders };
}

if (import.meta.url === `file://${process.argv[1]}`) {
  let failed = false;
  for (const file of process.argv.slice(2)) {
    const r = await checkWidget(readFileSync(file, "utf8"));
    const name = r.info ? `${r.info.name} (${r.info.sizes.join(", ")})` : file;
    console.log(`${r.problems.length ? "FAIL" : "ok  "} ${file}: ${name}, ${r.renders} renders`);
    r.problems.forEach((p) => console.log(`     problem: ${p}`));
    r.warnings.forEach((p) => console.log(`     warning: ${p}`));
    if (r.problems.length) failed = true;
  }
  process.exit(failed ? 1 : 0);
}
