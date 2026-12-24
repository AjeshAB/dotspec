// A DotWidget host for Node: runs a widget the way the Android and iOS hosts do, for tests,
// the checker and the AI maker's tooling. Node has full Intl, so dateParts uses it here.
import vm from "node:vm";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const here = dirname(fileURLToPath(import.meta.url));
export const RUNTIME = readFileSync(join(here, "dotwidget.js"), "utf8");

const WEEKDAYS = { Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6, Sun: 7 };

export function dateParts(ms, zone) {
  const tz = zone || "UTC";
  const f = new Intl.DateTimeFormat("en-US", {
    timeZone: tz, year: "numeric", month: "numeric", day: "numeric", hour: "numeric",
    minute: "numeric", second: "numeric", weekday: "short", hourCycle: "h23",
  });
  const p = Object.fromEntries(f.formatToParts(new Date(ms)).map((x) => [x.type, x.value]));
  const asUtc = Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour, +p.minute, +p.second);
  return {
    year: +p.year, month: +p.month, day: +p.day, hour: +p.hour, minute: +p.minute, second: +p.second,
    weekday: WEEKDAYS[p.weekday], offset: Math.round((asUtc - Math.floor(ms / 1000) * 1000) / 60000),
  };
}

/**
 * Loads a widget. fetchImpl(url) may return { status, body } for widgets that declare hosts.
 * Every call takes an input object and returns the parsed result.
 */
export function loadWidget(source, { fetchImpl, logs = [], timeoutMs = 2000 } = {}) {
  let input = "{}";
  const host = {
    input: () => input,
    log: (m) => logs.push(String(m)),
    dateParts: (ms, zone) => JSON.stringify(dateParts(ms, zone)),
    fetch: fetchImpl
      ? async (url, opts) => {
          try { return JSON.stringify(await fetchImpl(url, JSON.parse(opts))); } catch (e) { return JSON.stringify({ error: String(e.message || e) }); }
        }
      : undefined,
  };
  const context = vm.createContext({ __host: host });
  vm.runInContext(RUNTIME, context, { filename: "dotwidget.js" });
  vm.runInContext(source, context, { filename: "widget.js", timeout: timeoutMs });
  const call = (fn, arg) => {
    input = JSON.stringify(arg ?? {});
    return vm.runInContext(`__dotwidget.${fn}()`, context, { timeout: timeoutMs });
  };
  return {
    inspect: () => JSON.parse(call("inspect")),
    render: (arg) => JSON.parse(call("render", arg)),
    action: async (arg) => JSON.parse(await call("action", arg)),
    load: async (arg) => JSON.parse(await call("load", arg)),
    timeline: (arg) => JSON.parse(call("timeline", arg)),
    logs,
  };
}

export const SAMPLE_SYSTEM = {
  battery: { level: 82, fraction: 0.82, charging: false, plugged: null, saver: false, temperature: 31 },
  storage: { totalBytes: 128e9, freeBytes: 41e9, usedBytes: 87e9, usedFraction: 0.68 },
  memory: { totalBytes: 8e9, availBytes: 3.1e9, usedFraction: 0.61, low: false },
  network: { connected: true, type: "wifi", metered: false, vpn: false },
  power: { saver: false, thermal: "nominal" },
  audio: { ringer: "normal", volume: 0.6 },
  alarm: { next: null },
  dnd: { on: false },
  device: { platform: "android", model: "Pixel 9", os: "Android", osVersion: "16", uptimeMs: 3 * 86400000 },
};

export const SAMPLE_WEATHER = { temp: 29, high: 31, low: 24, condition: "Light rain", icon: "rain", place: "Kochi" };
export const SAMPLE_QUOTE = { text: "Small steps every day add up.", author: "DotWidget" };
