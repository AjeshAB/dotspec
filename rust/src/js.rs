//! Runs JavaScript widgets in QuickJS, for servers: check a widget before storing it, read what
//! it says about itself, and convert old JSON widgets to JavaScript.
//!
//! Every call gets a fresh QuickJS runtime with a memory limit and a time limit, and the widget
//! has no network: `fetch` fails, so `load()` is not run here.
//!
//! ```
//! let report = dotwidget_engine::js::check(r#"widget({ name: "Hi", sizes: ["small"], render() { return Column(Text("Hi")); } });"#);
//! assert!(report.problems.is_empty(), "{:?}", report.problems);
//! assert_eq!(report.name, "Hi");
//! ```

use crate::model::{DotWidgetSpec, Node, TapKind};
use rquickjs::{Context, Function, Object, Promise, Runtime};
use serde_json::{json, Value};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

/// The runtime every platform loads before a widget, exactly js/dotwidget.js.
pub const RUNTIME: &str = include_str!("../../js/dotwidget.js");
/// The JSON-to-JavaScript converter, exactly js/legacy.js.
pub const LEGACY: &str = include_str!("../../js/legacy.js");

const MEMORY: usize = 32 << 20;
const STACK: usize = 512 << 10;
const CALL_TIME: Duration = Duration::from_secs(2);
/// A fixed moment, so checks repeat: 20 Dec 2026, 09:30 UTC.
const NOW_MS: f64 = 1_797_759_000_000.0;

/// What a check found. A widget is fine to store when `problems` is empty.
#[derive(Debug, Clone, Default)]
pub struct Report {
    pub name: String,
    pub description: Option<String>,
    /// small, medium, large: the sizes the widget can show.
    pub sizes: Vec<String>,
    /// Phone data it reads.
    pub uses: Vec<String>,
    /// Hosts its load() may fetch from.
    pub hosts: Vec<String>,
    /// Its tick in milliseconds, 0 when it doesn't tick.
    pub tick: i32,
    /// What the user can change, as the runtime describes it.
    pub params: Value,
    /// The whole inspect() result.
    pub info: Value,
    /// One drawn tree per size, with sample data.
    pub trees: Vec<DotWidgetSpec>,
    /// Things that stop the widget from working: script errors, failed taps, invalid trees.
    pub problems: Vec<String>,
    /// Things the runtime fixed on the way, like a clamped padding.
    pub warnings: Vec<String>,
}

struct Engine {
    rt: Runtime,
    ctx: Context,
    deadline: Arc<AtomicU64>,
    start: Instant,
}

impl Engine {
    fn new(input: Arc<std::sync::Mutex<String>>) -> Result<Engine, String> {
        let rt = Runtime::new().map_err(|e| e.to_string())?;
        rt.set_memory_limit(MEMORY);
        rt.set_max_stack_size(STACK);
        let deadline = Arc::new(AtomicU64::new(u64::MAX));
        let start = Instant::now();
        let d = deadline.clone();
        rt.set_interrupt_handler(Some(Box::new(move || start.elapsed().as_millis() as u64 > d.load(Ordering::Relaxed))));
        let ctx = Context::full(&rt).map_err(|e| e.to_string())?;
        ctx.with(|ctx| -> rquickjs::Result<()> {
            let host = Object::new(ctx.clone())?;
            let inp = input.clone();
            host.set("input", Function::new(ctx.clone(), move || inp.lock().map(|s| s.clone()).unwrap_or_default())?)?;
            host.set("log", Function::new(ctx.clone(), |_m: String| ())?)?;
            host.set("dateParts", Function::new(ctx.clone(), |ms: f64, zone: Option<String>| date_parts(ms, zone.as_deref()))?)?;
            ctx.globals().set("__host", host)?;
            Ok(())
        })
        .map_err(|e| e.to_string())?;
        Ok(Engine { rt, ctx, deadline, start })
    }

    fn arm(&self) {
        let now = self.start.elapsed().as_millis() as u64;
        self.deadline.store(now + CALL_TIME.as_millis() as u64, Ordering::Relaxed);
    }

    /// Runs a script; returns its value as a string when it has one.
    fn eval(&self, code: &str) -> Result<Option<String>, String> {
        self.arm();
        self.ctx.with(|ctx| {
            let v: rquickjs::Value = ctx.eval(code).map_err(|e| describe(&ctx, e))?;
            Ok(v.as_string().and_then(|s| s.to_string().ok()))
        })
    }

    /// Runs an async entry point to the end.
    fn eval_async(&self, code: &str) -> Result<String, String> {
        self.arm();
        self.ctx.with(|ctx| {
            let p: Promise = ctx.eval(code).map_err(|e| describe(&ctx, e))?;
            p.finish::<String>().map_err(|e| describe(&ctx, e))
        })
    }
}

impl Drop for Engine {
    fn drop(&mut self) {
        self.rt.run_gc();
    }
}

fn describe(ctx: &rquickjs::Ctx<'_>, e: rquickjs::Error) -> String {
    if let rquickjs::Error::Exception = e {
        let ex = ctx.catch();
        if let Some(obj) = ex.as_object() {
            let msg: Option<String> = obj.get("message").ok();
            if let Some(m) = msg {
                return if m == "interrupted" { "The widget ran for too long.".into() } else { m };
            }
        }
        if let Some(s) = ex.as_string().and_then(|s| s.to_string().ok()) {
            return s;
        }
        return "The script threw an exception.".into();
    }
    if e.to_string().contains("interrupted") {
        return "The widget ran for too long.".into();
    }
    e.to_string()
}

/// Date parts in a zone, as the runtime's __host.dateParts wants them.
fn date_parts(ms: f64, zone: Option<&str>) -> String {
    use chrono::{Datelike, Offset, TimeZone, Timelike};
    let tz: chrono_tz::Tz = zone.and_then(|z| z.parse().ok()).unwrap_or(chrono_tz::UTC);
    let t = match tz.timestamp_millis_opt(ms as i64) {
        chrono::LocalResult::Single(t) => t,
        _ => return "null".into(),
    };
    json!({
        "year": t.year(), "month": t.month(), "day": t.day(),
        "hour": t.hour(), "minute": t.minute(), "second": t.second(),
        "weekday": t.weekday().number_from_monday(),
        "offset": t.offset().fix().local_minus_utc() / 60,
    })
    .to_string()
}

fn sample_input(size: &str, dark: bool, state: &Value) -> Value {
    json!({
        "size": size, "now": NOW_MS, "zone": "Asia/Kolkata", "lang": "en", "dark": dark, "platform": "server",
        "params": {}, "state": state,
        "system": {
            "battery": { "level": 82, "fraction": 0.82, "charging": false, "saver": false },
            "storage": { "totalBytes": 128_000_000_000u64, "freeBytes": 41_000_000_000u64, "usedBytes": 87_000_000_000u64, "usedFraction": 0.68 },
            "memory": { "totalBytes": 8_000_000_000u64, "availBytes": 3_100_000_000u64, "usedFraction": 0.61, "low": false },
            "network": { "connected": true, "type": "wifi", "metered": false, "vpn": false },
            "power": { "saver": false, "thermal": "nominal" },
            "audio": { "ringer": "normal", "volume": 0.6 },
            "alarm": { "next": null },
            "dnd": { "on": false },
            "device": { "platform": "android", "model": "Sample phone", "os": "Android", "osVersion": "16", "uptimeMs": 259_200_000 }
        },
        "weather": { "temp": 29, "high": 31, "low": 24, "condition": "Light rain", "icon": "rain", "place": "Kochi" },
        "quote": { "text": "Small steps every day add up.", "author": "DotWidget" }
    })
}

/// Loads a widget and reads what it says about itself.
pub fn inspect(source: &str) -> Result<Value, String> {
    let input = Arc::new(std::sync::Mutex::new(String::from("{}")));
    let e = Engine::new(input)?;
    e.eval(RUNTIME)?;
    e.eval(source)?;
    let raw = e.eval("__dotwidget.inspect()")?.ok_or("inspect returned nothing")?;
    serde_json::from_str(&raw).map_err(|e| e.to_string())
}

/// Checks a widget: loads it, draws every size it supports (light and dark) with sample phone
/// data, validates each tree, runs every action its trees can tap and draws again.
pub fn check(source: &str) -> Report {
    let mut report = Report::default();
    if source.len() > 64 * 1024 {
        report.problems.push(format!("The script is {} bytes; the limit is 65536.", source.len()));
        return report;
    }
    let input = Arc::new(std::sync::Mutex::new(String::from("{}")));
    let e = match Engine::new(input.clone()) {
        Ok(e) => e,
        Err(err) => {
            report.problems.push(err);
            return report;
        }
    };
    if let Err(err) = e.eval(RUNTIME) {
        report.problems.push(format!("runtime: {err}"));
        return report;
    }
    if let Err(err) = e.eval(source) {
        report.problems.push(format!("The script failed to load: {err}"));
        return report;
    }
    let info: Value = match e.eval("__dotwidget.inspect()").and_then(|v| v.ok_or_else(|| "nothing".to_string())) {
        Ok(raw) => serde_json::from_str(&raw).unwrap_or(Value::Null),
        Err(err) => {
            report.problems.push(format!("inspect failed: {err}"));
            return report;
        }
    };
    let strings = |k: &str| -> Vec<String> {
        info[k].as_array().map(|a| a.iter().filter_map(|v| v.as_str().map(String::from)).collect()).unwrap_or_default()
    };
    report.name = info["name"].as_str().unwrap_or("Widget").to_string();
    report.description = info["description"].as_str().map(String::from);
    report.sizes = strings("sizes");
    report.uses = strings("uses");
    report.hosts = strings("hosts");
    report.tick = info["tick"].as_i64().unwrap_or(0) as i32;
    report.params = info["params"].clone();
    collect_warnings(&info, "inspect", &mut report.warnings);
    let initial = info["initialState"].clone();
    report.info = info;

    let set = |v: Value| {
        if let Ok(mut s) = input.lock() {
            *s = v.to_string();
        }
    };
    let sizes = report.sizes.clone();
    for size in &sizes {
        if report.problems.iter().any(|p| p.contains("too long")) {
            break;
        }
        let mut state = initial.clone();
        for dark in [false, true] {
            set(sample_input(size, dark, &state));
            match draw(&e, &format!("{size}{}", if dark { " dark" } else { "" }), &mut report) {
                Some(spec) if !dark => {
                    // Every action the widget shows, once.
                    let mut seen = Vec::new();
                    for (name, args) in taps(&spec) {
                        if seen.contains(&(name.clone(), args.clone())) {
                            continue;
                        }
                        seen.push((name.clone(), args.clone()));
                        let mut inp = sample_input(size, false, &state);
                        inp["action"] = Value::String(name.clone());
                        inp["args"] = Value::String(args.clone().unwrap_or_else(|| "{}".into()));
                        set(inp);
                        match e.eval_async("__dotwidget.action()") {
                            Ok(raw) => {
                                let v: Value = serde_json::from_str(&raw).unwrap_or(Value::Null);
                                collect_warnings(&v, &format!("action {name}"), &mut report.warnings);
                                state = v["state"].clone();
                            }
                            Err(err) => report.problems.push(format!("{size}: action {name} failed: {err}")),
                        }
                    }
                    if !seen.is_empty() {
                        set(sample_input(size, false, &state));
                        draw(&e, &format!("{size} after taps"), &mut report);
                    }
                    report.trees.push(spec);
                }
                _ => {}
            }
        }
    }
    report
}

fn draw(e: &Engine, label: &str, report: &mut Report) -> Option<DotWidgetSpec> {
    let raw = match e.eval("__dotwidget.render()") {
        Ok(Some(raw)) => raw,
        Ok(None) => {
            report.problems.push(format!("{label}: render returned nothing"));
            return None;
        }
        Err(err) => {
            report.problems.push(format!("{label}: render failed: {err}"));
            return None;
        }
    };
    let v: Value = serde_json::from_str(&raw).unwrap_or(Value::Null);
    collect_warnings(&v, label, &mut report.warnings);
    let tree = v["spec"].clone();
    let (spec, checked) = crate::validate_value(&tree);
    let errors: Vec<_> = checked.issues.iter().filter(|i| i.severity == crate::Severity::Error).collect();
    if !errors.is_empty() {
        for i in errors {
            report.problems.push(format!("{label}: {} [{}] {}", i.path, i.code, i.message));
        }
        return None;
    }
    if spec.is_none() {
        report.problems.push(format!("{label}: render returned no tree"));
    }
    spec
}

fn collect_warnings(v: &Value, label: &str, out: &mut Vec<String>) {
    if let Some(list) = v["warnings"].as_array() {
        for w in list {
            let line = format!("{label}: {} {}", w["path"].as_str().unwrap_or(""), w["message"].as_str().unwrap_or(""));
            if !out.contains(&line) && out.len() < 50 {
                out.push(line);
            }
        }
    }
}

fn taps(spec: &DotWidgetSpec) -> Vec<(String, Option<String>)> {
    let mut out = Vec::new();
    let mut add = |t: &crate::model::TapAction| {
        if t.kind == TapKind::Action {
            if let Some(n) = &t.name {
                out.push((n.clone(), t.args.clone()));
            }
        }
    };
    if let Some(t) = &spec.tap {
        add(t);
    }
    spec.root.walk(1, &mut |n: &Node, _| {
        if let Some(t) = n.container().and_then(|c| c.tap) {
            add(t);
        }
    });
    out
}

/// Converts an old DotWidget JSON widget (v1 to v3) to JavaScript. Returns the source and notes
/// about anything that couldn't come across (games and html pages).
pub fn to_js(spec_json: &str, name: &str) -> Result<(String, Vec<String>), String> {
    let input = Arc::new(std::sync::Mutex::new(spec_json.to_string()));
    let e = Engine::new(input)?;
    e.eval(LEGACY)?;
    let call = format!("JSON.stringify(__legacy.toJs(__host.input(), {{ name: {} }}))", serde_json::to_string(name).unwrap_or_default());
    let raw = e.eval(&call)?.ok_or("The converter returned nothing")?;
    let v: Value = serde_json::from_str(&raw).map_err(|e| e.to_string())?;
    let source = v["source"].as_str().ok_or("No source")?.to_string();
    let notes = v["notes"].as_array().map(|a| a.iter().filter_map(|n| n.as_str().map(String::from)).collect()).unwrap_or_default();
    Ok((source, notes))
}
