//! Rust port of DotSpecValidator.kt. Same rules, same issue codes; both are checked
//! against samples/ and conformance/invalid.json so they cannot drift apart.

use crate::bindings::{self, Kind, Segment};
use crate::model::*;
use chrono::NaiveDate;
use regex::Regex;
use serde::Serialize;
use std::sync::LazyLock;

pub mod limits {
    pub const VERSION: i32 = 3;
    pub const V2: i32 = 2;
    pub const V3: i32 = 3;
    pub const V1: i32 = 1;
    pub const MAX_DEPTH: usize = 6;
    pub const MAX_NODES: usize = 30;
    pub const MAX_NODES_V2: usize = 40;
    pub fn max_nodes(v: i32) -> usize {
        if v >= 2 {
            MAX_NODES_V2
        } else {
            MAX_NODES
        }
    }
    pub const MAX_CHILDREN: usize = 10;
    pub const MAX_DATA_SOURCES: usize = 4;
    pub const PADDING_MAX: i32 = 32;
    pub const GAP_MAX: i32 = 24;
    pub const RADIUS_MAX: i32 = 32;
    pub const SPACER_MAX: i32 = 48;
    pub const TEXT_MAX_LEN: usize = 120;
    pub const LABEL_MAX_LEN: usize = 40;
    pub const CLOCK_LABEL_MAX_LEN: usize = 24;
    pub const MAX_LINES: (i32, i32) = (1, 4);
    pub const ICON: (i32, i32) = (12, 64);
    pub const RING: (i32, i32) = (16, 160);
    pub const THICKNESS: (i32, i32) = (2, 16);
    pub const SHAPE_SIZE: (i32, i32) = (1, 64);
    pub const RECT: (i32, i32) = (1, 320);
    pub const MIN_CONTRAST: f64 = 3.0;
    pub const GRADIENT_MAX_COLORS: usize = 3;
    pub const BORDER: (i32, i32) = (1, 4);
    pub const BOX: (i32, i32) = (1, 360);
    pub const TEXT_SIZE: (i32, i32) = (8, 120);
    pub const SEGMENTS_MAX: i32 = 60;
    pub const CHART_VALUES: (usize, usize) = (2, 32);
    pub const CHART_VALUE_MAX: f64 = 1_000_000.0;
    pub const CHART_SIZE: (i32, i32) = (16, 240);
    pub const CHART_GAP_MAX: i32 = 12;
    pub const CHART_RADIUS_MAX: i32 = 16;
    pub const LINE: (i32, i32) = (1, 8);
    pub const GRID_ROWS_MAX: i32 = 16;
    pub const GRID_COLS_MAX: i32 = 32;
    pub const GRID_MAX_CELLS: i32 = 400;
    pub const CELL: (i32, i32) = (2, 32);
    pub const CELL_GAP_MAX: i32 = 12;
    pub const DOTMATRIX_MAX_LEN: usize = 48;
    pub const DOT: (i32, i32) = (1, 12);
    pub const DOT_GAP_MAX: i32 = 6;
    pub const CLOCK: (i32, i32) = (32, 240);
    pub const BLUR_MAX: i32 = 24;
    pub const GAME_COLS: (i32, i32) = (6, 24);
    pub const GAME_ROWS: (i32, i32) = (5, 16);
    pub const GAME_SPEED: (i32, i32) = (1, 10);
    pub const MAX_GAMES: usize = 1;
    pub const HTML_MAX: usize = 16_000;
    pub const CSS_MAX: usize = 8_000;
    pub const JS_MAX: usize = 16_000;
    pub const MAX_HTML: usize = 1;
    pub const GAME_MAX_THINGS: usize = 8;
    pub const GAME_MAX_SPAWNS: usize = 8;
    pub const GAME_MAX_HITS: usize = 16;
    pub const GAME_ACTIONS_MAX: usize = 6;
    pub const GAME_EVERY_MAX: i32 = 10;
    pub const GAME_JUMP_MAX: i32 = 4;
    pub const GAME_TAIL_MAX: i32 = 32;
    pub const GAME_BODY_MAX: usize = 8;
    pub const GAME_BODY_REACH: i32 = 2;
    pub const GAME_FIRE_MAX: i32 = 8;
    pub const GAME_SPAWN_START_MAX: i32 = 64;
    pub const GAME_SPAWN_EVERY_MAX: i32 = 100;
    pub const GAME_KEEP_MAX: i32 = 16;
    pub const GAME_SPAWN_CELLS_MAX: usize = 64;
    pub const GAME_POINTS_MAX: i32 = 100;
    pub const GAME_LIVES_MAX: i32 = 9;
    pub const GAME_GOAL_MAX: i32 = 999;
    pub const GAME_MAX_ENTITIES: i32 = 120;
    pub const GAME_MAX_WHEN: usize = 8;
    pub const GAME_WHEN_AT_MAX: i32 = 9999;
    pub const GAME_OPACITY_MIN: f64 = 0.1;
    pub const GAME_EDGES: [&str; 4] = ["top", "bottom", "left", "right"];
    pub const SHEET_TITLE_MAX: usize = 40;
    pub const SHEET_LABEL_MAX: usize = 40;
    pub const SHEET_MAX_ROWS: usize = 6;
}
use limits::*;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "lowercase")]
pub enum Severity {
    Error,
    Warning,
}

#[derive(Debug, Clone, Serialize)]
pub struct Issue {
    pub path: String,
    pub code: &'static str,
    pub message: String,
    pub severity: Severity,
}

impl std::fmt::Display for Issue {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{} [{}] {}", self.path, self.code, self.message)
    }
}

#[derive(Debug, Clone, Default, Serialize)]
pub struct Report {
    pub issues: Vec<Issue>,
}

impl Report {
    pub fn errors(&self) -> impl Iterator<Item = &Issue> {
        self.issues.iter().filter(|i| i.severity == Severity::Error)
    }
    pub fn is_valid(&self) -> bool {
        self.errors().next().is_none()
    }
    pub(crate) fn error(&mut self, path: impl Into<String>, code: &'static str, message: impl Into<String>) {
        self.err(path, code, message)
    }
    fn err(&mut self, path: impl Into<String>, code: &'static str, message: impl Into<String>) {
        self.issues.push(Issue { path: path.into(), code, message: message.into(), severity: Severity::Error });
    }
    fn warn(&mut self, path: impl Into<String>, code: &'static str, message: impl Into<String>) {
        self.issues.push(Issue { path: path.into(), code, message: message.into(), severity: Severity::Warning });
    }
}

static HEX: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$").unwrap());
pub(crate) static COLOR_REF: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^(#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?|bg|fg|accent|muted)$").unwrap());
static ISO_DATE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[0-9]{4}-[0-9]{2}-[0-9]{2}$").unwrap());
pub(crate) static DATA_KEY: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[a-z][a-z0-9_]{0,15}$").unwrap());
static URL_LIKE: LazyLock<Regex> =
    LazyLock::new(|| Regex::new(r"(?i)(://|www\.|\b[a-z0-9-]+\.(com|net|org|in|io|app|xyz|me|co|ly|link|gg|tv)\b)").unwrap());
static CONTROL: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"[\x00-\x08\x0B\x0C\x0E-\x1F\x7F]").unwrap());

/// Parse with the same strictness as the Kotlin reference (unknown keys and node types are errors).
pub fn parse(json: &str) -> Result<DotSpec, String> {
    serde_json::from_str::<DotSpec>(json).map_err(|e| e.to_string())
}

pub fn validate_json(json: &str) -> Report {
    match parse(json) {
        Ok(spec) => validate(&spec),
        Err(e) => {
            let mut r = Report::default();
            r.err("$", "parse", e);
            r
        }
    }
}

pub fn validate_value(value: &serde_json::Value) -> (Option<DotSpec>, Report) {
    match serde_json::from_value::<DotSpec>(value.clone()) {
        Ok(spec) => {
            let r = validate(&spec);
            (Some(spec), r)
        }
        Err(e) => {
            let mut r = Report::default();
            r.err("$", "parse", e.to_string());
            (None, r)
        }
    }
}

pub fn parse_date(s: &str) -> Option<NaiveDate> {
    if !ISO_DATE.is_match(s) {
        return None;
    }
    NaiveDate::parse_from_str(s, "%Y-%m-%d").ok()
}

/// Length as Kotlin and Swift count it (UTF-16 code units).
pub(crate) fn len16(s: &str) -> usize {
    s.encode_utf16().count()
}

pub fn validate(spec: &DotSpec) -> Report {
    let mut r = Report::default();
    if spec.v < V1 || spec.v > VERSION {
        r.err("$.v", "version", format!("Unknown DotSpec version {}; use 1, 2 or {VERSION}.", spec.v));
    } else {
        if spec.v < 2 {
            for f in crate::versions::v2_features(spec) {
                r.err(f.path, "version", format!("This uses {}, which needs DotSpec v2; set \"v\": 2.", f.what));
            }
        }
        if spec.v < 3 {
            for f in crate::versions::v3_features(spec) {
                r.err(f.path, "version", format!("This uses {}, which needs DotSpec v3; set \"v\": 3.", f.what));
            }
        }
    }

    let t = &spec.theme;
    for (k, v) in [("bg", &t.bg), ("fg", &t.fg), ("accent", &t.accent), ("muted", &t.muted)] {
        if !HEX.is_match(v) {
            r.err(format!("$.theme.{k}"), "color", "Theme colours must be hex like #1A1A1A or #1A1A1ACC.");
        }
    }
    range(&mut r, "$.theme.radius", t.radius, 0, RADIUS_MAX);
    if let (Some(bg), Some(fg)) = (parse_hex(&t.bg), parse_hex(&t.fg)) {
        let c = contrast(bg, fg);
        if c < MIN_CONTRAST {
            r.warn("$.theme", "contrast", format!("fg on bg contrast is {:.1}:1; aim for at least {MIN_CONTRAST:.1}:1.", c));
        }
    }

    if spec.data.len() > MAX_DATA_SOURCES {
        r.err("$.data", "data_count", format!("At most {MAX_DATA_SOURCES} data sources."));
    }
    for (key, src) in &spec.data {
        let p = format!("$.data.{key}");
        if !DATA_KEY.is_match(key) {
            r.err(&p, "data_key", "Data keys are lowercase letters, digits and _, starting with a letter, up to 16 chars.");
        }
        if bindings::is_global(key) {
            r.err(&p, "data_key", format!("\"{key}\" is a built-in namespace; pick another key."));
        }
        match src {
            DataSource::Countdown(c) => {
                let to = parse_date(&c.to);
                if to.is_none() {
                    r.err(format!("{p}.to"), "date", "Use a real date in YYYY-MM-DD form.");
                }
                if let Some(from) = &c.from {
                    match parse_date(from) {
                        None => r.err(format!("{p}.from"), "date", "Use a real date in YYYY-MM-DD form."),
                        Some(f) => {
                            if let Some(t) = to {
                                if f >= t {
                                    r.err(format!("{p}.from"), "date_order", "from must be before to.");
                                }
                            }
                        }
                    }
                }
                if let Some(l) = &c.label {
                    text(&mut r, &format!("{p}.label"), l, LABEL_MAX_LEN);
                }
            }
            DataSource::Clock(c) => {
                if c.tz.parse::<chrono_tz::Tz>().is_err() {
                    r.err(format!("{p}.tz"), "timezone", format!("Unknown time zone \"{}\". Use an IANA id like Asia/Dubai.", c.tz));
                }
                if let Some(l) = &c.label {
                    text(&mut r, &format!("{p}.label"), l, CLOCK_LABEL_MAX_LEN);
                }
            }
        }
    }

    if let Some(t) = &spec.tap {
        check_tap(spec, t, "$.tap", &mut r);
    }

    let mut count = 0usize;
    let mut max_depth = 0usize;
    visit(spec, &spec.root, "$.root".to_string(), 1, &mut count, &mut max_depth, &mut r);
    let max = max_nodes(spec.v);
    if count > max {
        let more = if spec.v < 2 && count <= MAX_NODES_V2 { format!(" DotSpec v2 allows {MAX_NODES_V2}.") } else { String::new() };
        r.err("$.root", "node_count", format!("Too many nodes ({count}); the limit is {max}.{more}"));
    }
    let games = count_games(&spec.root);
    if games > MAX_GAMES {
        r.err("$.root", "games", format!("A widget can have only one game node (found {games})."));
    }
    let mut pages = 0usize;
    spec.root.walk(1, &mut |n, _| {
        if matches!(n, Node::Html(_)) {
            pages += 1
        }
    });
    if pages > MAX_HTML {
        r.err("$.root", "html", format!("A widget can have only one html node (found {pages})."));
    }
    if max_depth > MAX_DEPTH {
        r.err("$.root", "depth", format!("Tree is {max_depth} levels deep; the limit is {MAX_DEPTH}."));
    }
    r
}

fn visit(spec: &DotSpec, node: &Node, path: String, depth: usize, count: &mut usize, max_depth: &mut usize, r: &mut Report) {
    *count += 1;
    *max_depth = (*max_depth).max(depth);
    check_node(spec, node, &path, r);
    if let Some(c) = node.container() {
        for (i, child) in c.children.iter().enumerate() {
            visit(spec, child, format!("{path}.children[{i}]"), depth + 1, count, max_depth, r);
        }
    }
}

fn count_games(node: &Node) -> usize {
    let own = usize::from(matches!(node, Node::Game(_)));
    own + node.container().map_or(0, |c| c.children.iter().map(count_games).sum())
}

pub(crate) fn color(r: &mut Report, p: String, v: Option<&str>) {
    if let Some(v) = v {
        if !COLOR_REF.is_match(v) {
            r.err(p, "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.");
        }
    }
}

fn check_node(spec: &DotSpec, node: &Node, path: &str, r: &mut Report) {
    if let Some(c) = node.container() {
        if c.children.is_empty() {
            r.err(format!("{path}.children"), "empty", "A container needs at least one child.");
        }
        if c.children.len() > MAX_CHILDREN {
            r.err(format!("{path}.children"), "children", format!("At most {MAX_CHILDREN} children per container."));
        }
        range(r, &format!("{path}.padding"), c.padding, 0, PADDING_MAX);
        range(r, &format!("{path}.radius"), c.radius, 0, RADIUS_MAX);
        color(r, format!("{path}.bg"), c.bg);
        for (name, v) in c.pads {
            if let Some(v) = v {
                range(r, &format!("{path}.{name}"), v, 0, PADDING_MAX);
            }
        }
        if let Some(g) = c.gradient {
            if g.colors.len() < 2 || g.colors.len() > GRADIENT_MAX_COLORS {
                r.err(format!("{path}.gradient.colors"), "gradient", format!("A gradient needs 2 or {GRADIENT_MAX_COLORS} colours."));
            }
            for (i, col) in g.colors.iter().enumerate() {
                color(r, format!("{path}.gradient.colors[{i}]"), Some(col));
            }
            range(r, &format!("{path}.gradient.angle"), g.angle, 0, 359);
        }
        color(r, format!("{path}.border"), c.border);
        range(r, &format!("{path}.borderWidth"), c.border_width, BORDER.0, BORDER.1);
        if let Some(w) = c.width {
            range(r, &format!("{path}.width"), w, BOX.0, BOX.1);
        }
        if let Some(h) = c.height {
            range(r, &format!("{path}.height"), h, BOX.0, BOX.1);
        }
        if let Some(t) = c.tap {
            check_tap(spec, t, &format!("{path}.tap"), r);
        }
    }
    match node {
        Node::Column(n) => range(r, &format!("{path}.gap"), n.gap, 0, GAP_MAX),
        Node::Row(n) => range(r, &format!("{path}.gap"), n.gap, 0, GAP_MAX),
        Node::Stack(_) => {}
        Node::Spacer(n) => {
            if let Some(s) = n.size {
                range(r, &format!("{path}.size"), s, 0, SPACER_MAX)
            }
        }
        Node::Text(n) => {
            text(r, &format!("{path}.value"), &n.value, TEXT_MAX_LEN);
            range(r, &format!("{path}.maxLines"), n.max_lines, MAX_LINES.0, MAX_LINES.1);
            color(r, format!("{path}.color"), Some(&n.color));
            if let Some(sz) = n.size {
                range(r, &format!("{path}.size"), sz, TEXT_SIZE.0, TEXT_SIZE.1);
            }
            template(spec, &format!("{path}.value"), &n.value, r);
        }
        Node::Icon(n) => {
            range(r, &format!("{path}.size"), n.size, ICON.0, ICON.1);
            color(r, format!("{path}.color"), Some(&n.color));
            if let Some(b) = bindings::single(&n.name) {
                let ok = matches!(bindings::lookup(spec, &b), Some(d) if d.kind == Kind::Icon);
                if !ok {
                    r.err(format!("{path}.name"), "binding", format!("{b} is not an icon binding; use {{{{weather.icon}}}} or a bundled icon name."));
                }
            } else if !ICON_NAMES.contains(&n.name.as_str()) && !ICON_NAMES_V2.contains(&n.name.as_str()) {
                let mut names: Vec<&str> = ICON_NAMES.iter().chain(ICON_NAMES_V2.iter()).copied().collect();
                names.sort();
                r.err(format!("{path}.name"), "icon", format!("Unknown icon \"{}\". Bundled icons: {}.", n.name, names.join(", ")));
            }
        }
        Node::Progress(n) => {
            range(r, &format!("{path}.size"), n.size, RING.0, RING.1);
            range(r, &format!("{path}.thickness"), n.thickness, THICKNESS.0, THICKNESS.1);
            color(r, format!("{path}.color"), Some(&n.color));
            color(r, format!("{path}.track"), Some(&n.track));
            range(r, &format!("{path}.segments"), n.segments, 0, SEGMENTS_MAX);
            fraction(spec, &format!("{path}.value"), &n.value, r);
        }
        Node::Shape(n) => {
            range(r, &format!("{path}.size"), n.size, SHAPE_SIZE.0, SHAPE_SIZE.1);
            if let Some(w) = n.width {
                range(r, &format!("{path}.width"), w, RECT.0, RECT.1);
            }
            if let Some(h) = n.height {
                range(r, &format!("{path}.height"), h, RECT.0, RECT.1);
            }
            range(r, &format!("{path}.radius"), n.radius, 0, RADIUS_MAX);
            color(r, format!("{path}.color"), Some(&n.color));
        }
        Node::Chart(n) => {
            if n.values.len() < CHART_VALUES.0 || n.values.len() > CHART_VALUES.1 {
                r.err(format!("{path}.values"), "values", format!("A chart needs {} to {} values.", CHART_VALUES.0, CHART_VALUES.1));
            }
            for (i, v) in n.values.iter().enumerate() {
                if !v.is_finite() || *v < 0.0 || *v > CHART_VALUE_MAX {
                    r.err(format!("{path}.values[{i}]"), "range", format!("Chart values go from 0 to {}.", CHART_VALUE_MAX as i64));
                }
            }
            if let Some(m) = n.max {
                if !m.is_finite() || m <= 0.0 || m > CHART_VALUE_MAX {
                    r.err(format!("{path}.max"), "range", format!("max must be above 0 and at most {}.", CHART_VALUE_MAX as i64));
                }
            }
            if let Some(h) = n.highlight {
                if h < 0 || h as usize >= n.values.len() {
                    r.err(format!("{path}.highlight"), "range", format!("highlight is an index into values: 0 to {}.", n.values.len() as i64 - 1));
                }
            }
            range(r, &format!("{path}.height"), n.height, CHART_SIZE.0, CHART_SIZE.1);
            if let Some(w) = n.width {
                range(r, &format!("{path}.width"), w, CHART_SIZE.0, BOX.1);
            }
            range(r, &format!("{path}.gap"), n.gap, 0, CHART_GAP_MAX);
            range(r, &format!("{path}.radius"), n.radius, 0, CHART_RADIUS_MAX);
            range(r, &format!("{path}.thickness"), n.thickness, LINE.0, LINE.1);
            color(r, format!("{path}.color"), Some(&n.color));
            color(r, format!("{path}.dim"), Some(&n.dim));
            color(r, format!("{path}.track"), n.track.as_deref());
        }
        Node::Grid(n) => {
            range(r, &format!("{path}.rows"), n.rows, 1, GRID_ROWS_MAX);
            range(r, &format!("{path}.cols"), n.cols, 1, GRID_COLS_MAX);
            let cells = n.rows.saturating_mul(n.cols);
            if cells > GRID_MAX_CELLS {
                r.err(path, "cells", format!("The grid has {cells} cells; the limit is {GRID_MAX_CELLS}."));
            }
            if n.values.is_some() && n.progress.is_some() {
                r.err(path, "grid", "Use values or progress, not both.");
            }
            if let Some(vs) = &n.values {
                if vs.len() as i64 > cells as i64 {
                    r.err(format!("{path}.values"), "values", format!("values has {} entries but the grid has {cells} cells.", vs.len()));
                }
                for (i, v) in vs.iter().enumerate() {
                    if !v.is_finite() || *v < 0.0 || *v > 1.0 {
                        r.err(format!("{path}.values[{i}]"), "range", "Grid values go from 0 to 1.");
                    }
                }
            }
            if let Some(p) = &n.progress {
                fraction(spec, &format!("{path}.progress"), p, r);
            }
            range(r, &format!("{path}.cell"), n.cell, CELL.0, CELL.1);
            range(r, &format!("{path}.gap"), n.gap, 0, CELL_GAP_MAX);
            color(r, format!("{path}.color"), Some(&n.color));
            color(r, format!("{path}.track"), Some(&n.track));
        }
        Node::Dotmatrix(n) => {
            let p = format!("{path}.value");
            text(r, &p, &n.value, DOTMATRIX_MAX_LEN);
            template(spec, &p, &n.value, r);
            if let Ok(segs) = bindings::parse(&n.value) {
                let mut bad: Vec<char> = Vec::new();
                for seg in segs {
                    if let Segment::Literal(t) = seg {
                        for c in t.chars() {
                            if !crate::versions::dotmatrix_supports(c) && !bad.contains(&c) {
                                bad.push(c);
                            }
                        }
                    }
                }
                if !bad.is_empty() {
                    let list: Vec<String> = bad.iter().map(|c| format!("\"{c}\"")).collect();
                    r.err(
                        p,
                        "glyph",
                        format!("The dot-matrix font has no {}. It has digits, A to Z, space and : . , - + / % ' ! ? # °.", list.join(" ")),
                    );
                }
            }
            range(r, &format!("{path}.dot"), n.dot, DOT.0, DOT.1);
            range(r, &format!("{path}.gap"), n.gap, 0, DOT_GAP_MAX);
            color(r, format!("{path}.color"), Some(&n.color));
            color(r, format!("{path}.off"), n.off.as_deref());
        }
        Node::Clock(n) => {
            range(r, &format!("{path}.size"), n.size, CLOCK.0, CLOCK.1);
            color(r, format!("{path}.face"), n.face.as_deref());
            color(r, format!("{path}.hands"), Some(&n.hands));
            color(r, format!("{path}.accent"), Some(&n.accent));
            color(r, format!("{path}.tickColor"), Some(&n.tick_color));
            if let Some(z) = &n.zone {
                if !matches!(spec.data.get(z), Some(DataSource::Clock(_))) {
                    r.err(
                        format!("{path}.zone"),
                        "zone",
                        "zone must name a clock data source, e.g. {\"dubai\": {\"source\": \"clock\", \"tz\": \"Asia/Dubai\"}}.",
                    );
                }
            }
        }
        Node::Game(n) => {
            range(r, &format!("{path}.cols"), n.cols, GAME_COLS.0, GAME_COLS.1);
            range(r, &format!("{path}.rows"), n.rows, GAME_ROWS.0, GAME_ROWS.1);
            range(r, &format!("{path}.cell"), n.cell, CELL.0, CELL.1);
            range(r, &format!("{path}.gap"), n.gap, 0, CELL_GAP_MAX);
            range(r, &format!("{path}.speed"), n.speed, GAME_SPEED.0, GAME_SPEED.1);
            color(r, format!("{path}.color"), Some(&n.color));
            color(r, format!("{path}.target"), Some(&n.target));
            color(r, format!("{path}.track"), Some(&n.track));
            match (&n.kind, &n.rules) {
                (None, None) => r.err(path, "game", "A game needs kind (snake or shooter) or rules (v3)."),
                (Some(_), Some(_)) => r.err(path, "game", "Use kind or rules, not both."),
                _ => {}
            }
            if let Some(rules) = &n.rules {
                crate::games::check(rules, n.cols, n.rows, &format!("{path}.rules"), r);
            }
        }
        Node::Html(n) => crate::html::check(n, path, r),
        Node::Image(n) => {
            if !DATA_KEY.is_match(&n.src) {
                r.err(
                    format!("{path}.src"),
                    "image_src",
                    "src is a key the app supplies a picture for: lowercase letters, digits and _, up to 16 chars. Links are not allowed.",
                );
            }
            if let Some(w) = n.width {
                range(r, &format!("{path}.width"), w, BOX.0, BOX.1);
            }
            if let Some(h) = n.height {
                range(r, &format!("{path}.height"), h, BOX.0, BOX.1);
            }
            range(r, &format!("{path}.radius"), n.radius, 0, RADIUS_MAX);
            range(r, &format!("{path}.blur"), n.blur, 0, BLUR_MAX);
            color(r, format!("{path}.scrim"), n.scrim.as_deref());
        }
    }
}

/// URL schemes a tap may never open: web pages, files, scripts, calls and messages.
pub const BLOCKED_SCHEMES: [&str; 16] = [
    "http", "https", "file", "ftp", "javascript", "data", "about", "blob", "content", "intent", "tel", "telprompt", "sms", "mailto",
    "facetime", "facetime-audio",
];
static ANDROID_PACKAGE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$").unwrap());
static IOS_SCHEME: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[a-zA-Z][a-zA-Z0-9+.-]{0,31}$").unwrap());

/// v3 tap actions. Same checks and order as checkTap in DotSpecValidator.kt; code "tap".
pub(crate) fn check_tap(spec: &DotSpec, t: &TapAction, path: &str, r: &mut Report) {
    let sheet_fields = t.text.is_some() || !t.rows.is_empty();
    let app_fields = t.android.is_some() || t.ios.is_some();
    match t.kind {
        TapKind::Sheet => {
            if t.title.is_none() && t.text.is_none() && t.rows.is_empty() {
                r.err(path, "tap", "A sheet needs a title, text or rows.");
            }
            if app_fields {
                r.err(path, "tap", "android and ios are only for do app.");
            }
        }
        TapKind::App => {
            if !app_fields {
                r.err(path, "tap", "do app needs an android package, an ios URL scheme, or both.");
            }
            if sheet_fields {
                r.err(path, "tap", "text and rows are only for do sheet.");
            }
        }
        TapKind::Open | TapKind::None => {
            if t.title.is_some() || sheet_fields || app_fields {
                let k = if t.kind == TapKind::Open { "open" } else { "none" };
                r.err(path, "tap", format!("do {k} takes no other fields."));
            }
        }
    }
    if let Some(s) = &t.title {
        text(r, &format!("{path}.title"), s, SHEET_TITLE_MAX);
        template(spec, &format!("{path}.title"), s, r);
    }
    if let Some(s) = &t.text {
        text(r, &format!("{path}.text"), s, TEXT_MAX_LEN);
        template(spec, &format!("{path}.text"), s, r);
    }
    if t.rows.len() > SHEET_MAX_ROWS {
        r.err(format!("{path}.rows"), "tap", format!("At most {SHEET_MAX_ROWS} rows."));
    }
    for (i, row) in t.rows.iter().enumerate() {
        for (field, v) in [("label", &row.label), ("value", &row.value)] {
            let p = format!("{path}.rows[{i}].{field}");
            text(r, &p, v, SHEET_LABEL_MAX);
            template(spec, &p, v, r);
        }
    }
    if let Some(a) = &t.android {
        if !ANDROID_PACKAGE.is_match(a) || len16(a) > 100 {
            r.err(format!("{path}.android"), "tap", "Use an Android package id like com.spotify.music.");
        }
    }
    if let Some(i) = &t.ios {
        if !IOS_SCHEME.is_match(i) {
            r.err(format!("{path}.ios"), "tap", "Use an iOS URL scheme name like spotify, without :// or a path.");
        } else if BLOCKED_SCHEMES.contains(&i.to_lowercase().as_str()) {
            r.err(format!("{path}.ios"), "tap", "Taps open apps, not web pages, files, calls or messages.");
        }
    }
}

/// A 0..1 literal or one numeric binding (progress values, grid progress).
fn fraction(spec: &DotSpec, p: &str, value: &str, r: &mut Report) {
    if let Some(lit) = kotlin_double(value.trim()) {
        if !(0.0..=1.0).contains(&lit) {
            r.err(p, "range", "Progress value must be between 0 and 1.");
        }
    } else if let Some(b) = bindings::single(value) {
        match bindings::lookup(spec, &b) {
            Some(d) if d.kind == Kind::Number => {
                if b.field == "progress" && !countdown_has_from(spec, &b.namespace) {
                    r.err(p, "binding", format!("{b} needs a from date on data source \"{}\".", b.namespace));
                }
            }
            _ => r.err(
                p,
                "binding",
                format!("{b} is not a numeric binding. Try {{{{battery.fraction}}}}, {{{{date.year_progress}}}} or a countdown's progress."),
            ),
        }
    } else {
        r.err(p, "value", "Use a number from 0 to 1 or one numeric binding.");
    }
}

/// A countdown data source without `from` has no progress. Returns true for non-countdowns.
fn countdown_has_from(spec: &DotSpec, ns: &str) -> bool {
    match spec.data.get(ns) {
        Some(DataSource::Countdown(c)) => c.from.is_some(),
        _ => true,
    }
}

/// Kotlin's String.toDoubleOrNull accepts forms Rust's parser also accepts for our inputs;
/// reject "inf"/"nan" spellings that Kotlin would not.
fn kotlin_double(s: &str) -> Option<f64> {
    if s.is_empty() || s.chars().any(|c| c.is_ascii_alphabetic() && c != 'e' && c != 'E') {
        return None;
    }
    s.parse::<f64>().ok()
}

pub(crate) fn template(spec: &DotSpec, path: &str, value: &str, r: &mut Report) {
    let segments = match bindings::parse(value) {
        Ok(s) => s,
        Err(e) => {
            r.err(path, "binding", e);
            return;
        }
    };
    for seg in segments {
        let Segment::Ref(b) = seg else { continue };
        match bindings::lookup(spec, &b) {
            None => r.err(path, "binding", format!("Unknown binding {b}. {}", hint(spec, &b))),
            Some(d) if d.kind == Kind::Icon => r.err(path, "binding", format!("{b} is an icon; use it in an icon node.")),
            Some(_) if b.field.starts_with("progress") && !countdown_has_from(spec, &b.namespace) => {
                r.err(path, "binding", format!("{b} needs a from date on data source \"{}\".", b.namespace))
            }
            _ => {}
        }
    }
}

fn hint(spec: &DotSpec, b: &bindings::Binding) -> String {
    let fields: Option<Vec<&str>> = bindings::global(&b.namespace)
        .map(|defs| defs.iter().map(|d| d.field).collect())
        .or_else(|| spec.data.get(&b.namespace).map(|src| bindings::fields_for(src).iter().map(|d| d.field).collect()));
    match fields {
        Some(f) => format!("Fields of {}: {}.", b.namespace, f.join(", ")),
        None => {
            let mut ns: Vec<String> = bindings::GLOBALS.iter().map(|(n, _)| n.to_string()).collect();
            ns.extend(spec.data.keys().cloned());
            format!("Namespaces: {}.", ns.join(", "))
        }
    }
}

pub(crate) fn text(r: &mut Report, path: &str, s: &str, max: usize) {
    let n = len16(s);
    if n > max {
        r.err(path, "length", format!("Text is {n} characters; the limit is {max}."));
    }
    if URL_LIKE.is_match(s) {
        r.err(path, "url", "Links and web addresses are not allowed in widgets.");
    }
    if CONTROL.is_match(s) {
        r.err(path, "control_chars", "Remove control characters.");
    }
}

pub(crate) fn range(r: &mut Report, path: &str, v: i32, min: i32, max: i32) {
    if v < min || v > max {
        r.err(path, "range", format!("Must be between {min} and {max} (got {v})."));
    }
}

/// "#RRGGBB[AA]" to (r, g, b) in 0..=255; alpha ignored for contrast, as in Colors.kt.
pub fn parse_hex(s: &str) -> Option<(u8, u8, u8)> {
    if !HEX.is_match(s) {
        return None;
    }
    let p = |i: usize| u8::from_str_radix(&s[i..i + 2], 16).ok();
    Some((p(1)?, p(3)?, p(5)?))
}

pub fn contrast(a: (u8, u8, u8), b: (u8, u8, u8)) -> f64 {
    let la = luminance(a);
    let lb = luminance(b);
    let (hi, lo) = if la > lb { (la, lb) } else { (lb, la) };
    (hi + 0.05) / (lo + 0.05)
}

fn luminance((r, g, b): (u8, u8, u8)) -> f64 {
    let ch = |c: u8| {
        let s = c as f64 / 255.0;
        if s <= 0.03928 {
            s / 12.92
        } else {
            ((s + 0.055) / 1.055).powf(2.4)
        }
    };
    0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
}
