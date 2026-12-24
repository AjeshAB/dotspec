//! Bindings like {{time.hm}} or {{onam.days}}: the same table as Bindings.kt.

use crate::model::{DataSource, DotWidgetSpec};
use regex::Regex;
use std::sync::LazyLock;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Kind {
    Text,
    Number,
    Icon,
}

#[derive(Debug, Clone, Copy)]
pub struct Def {
    pub field: &'static str,
    pub kind: Kind,
    pub example: &'static str,
}

const fn d(field: &'static str, kind: Kind, example: &'static str) -> Def {
    Def { field, kind, example }
}

use Kind::*;

pub const GLOBALS: &[(&str, &[Def])] = &[
    ("time", &[d("hm", Text, "14:05"), d("hm12", Text, "2:05"), d("ampm", Text, "PM"), d("hour", Text, "14"), d("hour12", Text, "2"), d("minute", Text, "05")]),
    (
        "date",
        &[
            d("day", Text, "18"),
            d("day2", Text, "08"),
            d("weekday", Text, "Friday"),
            d("weekday_short", Text, "Fri"),
            d("month", Text, "December"),
            d("month_short", Text, "Dec"),
            d("month_num", Text, "12"),
            d("year", Text, "2026"),
            d("weekday_ml", Text, "വെള്ളി"),
            d("month_ml", Text, "ഡിസംബർ"),
            d("weekday_hi", Text, "शुक्रवार"),
            d("month_hi", Text, "दिसंबर"),
            d("weekday_ta", Text, "வெள்ளி"),
            d("month_ta", Text, "டிசம்பர்"),
            d("day_of_year", Text, "352"),
            d("year_progress", Number, "0.96"),
            d("year_progress_pct", Text, "96"),
            d("month_progress", Number, "0.58"),
            d("day_progress", Number, "0.59"),
            d("day_progress_pct", Text, "59"),
        ],
    ),
    ("battery", &[d("level", Text, "82"), d("fraction", Number, "0.82"), d("state", Text, "Charging")]),
    (
        "weather",
        &[d("temp", Text, "29"), d("high", Text, "31"), d("low", Text, "24"), d("condition", Text, "Light rain"), d("place", Text, "Kochi"), d("icon", Icon, "rain")],
    ),
    ("quote", &[d("text", Text, "Well begun is half done."), d("author", Text, "Aristotle")]),
];

const COUNTDOWN: &[Def] = &[
    d("days", Text, "251"),
    d("weeks", Text, "35"),
    d("label", Text, "Onam"),
    d("date", Text, "26 Aug"),
    d("progress", Number, "0.31"),
    d("progress_pct", Text, "31"),
];

const CLOCK: &[Def] = &[d("hm", Text, "18:35"), d("hm12", Text, "6:35"), d("ampm", Text, "PM"), d("weekday_short", Text, "Fri"), d("label", Text, "Dubai")];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Binding {
    pub namespace: String,
    pub field: String,
}

impl std::fmt::Display for Binding {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{{{{{}.{}}}}}", self.namespace, self.field)
    }
}

pub fn global(ns: &str) -> Option<&'static [Def]> {
    GLOBALS.iter().find(|(n, _)| *n == ns).map(|(_, defs)| *defs)
}

pub fn is_global(ns: &str) -> bool {
    global(ns).is_some()
}

pub fn fields_for(src: &DataSource) -> &'static [Def] {
    match src {
        DataSource::Countdown(_) => COUNTDOWN,
        DataSource::Clock(_) => CLOCK,
    }
}

pub fn lookup(spec: &DotWidgetSpec, b: &Binding) -> Option<Def> {
    if let Some(defs) = global(&b.namespace) {
        return defs.iter().find(|d| d.field == b.field).copied();
    }
    let src = spec.data.get(&b.namespace)?;
    fields_for(src).iter().find(|d| d.field == b.field).copied()
}

/// Every binding a spec may use, as "ns.field" (for docs or a generation prompt).
pub fn available(spec: &DotWidgetSpec) -> Vec<String> {
    let mut out: Vec<String> = GLOBALS.iter().flat_map(|(ns, defs)| defs.iter().map(move |d| format!("{ns}.{}", d.field))).collect();
    for (key, src) in &spec.data {
        out.extend(fields_for(src).iter().map(|d| format!("{key}.{}", d.field)));
    }
    out
}

// Kotlin's \s on the JVM is ASCII whitespace; match it exactly.
static BINDING: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"\{\{[ \t\n\x0B\x0C\r]*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)[ \t\n\x0B\x0C\r]*\}\}").unwrap());
static SINGLE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^\{\{[ \t\n\x0B\x0C\r]*([a-z][a-z0-9_]*)\.([a-z][a-z0-9_]*)[ \t\n\x0B\x0C\r]*\}\}$").unwrap());

#[derive(Debug, Clone, PartialEq)]
pub enum Segment {
    Literal(String),
    Ref(Binding),
}

/// Split a template into literals and bindings. Stray braces are an error, as in the Kotlin reference.
pub fn parse(template: &str) -> Result<Vec<Segment>, String> {
    let mut out = Vec::new();
    let mut last = 0;
    for c in BINDING.captures_iter(template) {
        let m = c.get(0).unwrap();
        if m.start() > last {
            out.push(literal(&template[last..m.start()])?);
        }
        out.push(Segment::Ref(Binding { namespace: c[1].to_string(), field: c[2].to_string() }));
        last = m.end();
    }
    if last < template.len() {
        out.push(literal(&template[last..])?);
    }
    Ok(out)
}

fn literal(text: &str) -> Result<Segment, String> {
    if text.contains("{{") || text.contains("}}") {
        let near: String = text.chars().take(24).collect();
        return Err(format!("Malformed binding near \"{near}\". Use {{{{namespace.field}}}}."));
    }
    Ok(Segment::Literal(text.to_string()))
}

/// The string is exactly one binding, e.g. "{{battery.fraction}}".
pub fn single(value: &str) -> Option<Binding> {
    let c = SINGLE.captures(value.trim())?;
    Some(Binding { namespace: c[1].to_string(), field: c[2].to_string() })
}
