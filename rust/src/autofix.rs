//! Repairs small, unambiguous problems in generated or hand-written specs (out-of-range numbers, long text, too many
//! children) so a nearly-right answer does not cost a retry. Mirrors AutoFix.kt.

use crate::model::*;
use crate::validate::limits::*;

pub fn fix(spec: &DotSpec) -> (DotSpec, Vec<String>) {
    let mut fixes = Vec::new();
    let mut out = spec.clone();
    clamp(&mut fixes, "$.theme.radius", &mut out.theme.radius, 0, RADIUS_MAX);
    fix_node(&mut fixes, &mut out.root, "$.root");
    // An unknown version becomes the lowest one that covers the spec; a v1 spec that uses
    // v2 features is moved up to v2.
    let needed = crate::versions::required(&out);
    let v = if spec.v < V1 || spec.v > VERSION || spec.v < needed { needed } else { spec.v };
    if v != spec.v {
        fixes.push(format!("$.v set to {v}"));
    }
    out.v = v;
    (out, fixes)
}

fn clamp(fixes: &mut Vec<String>, path: &str, v: &mut i32, min: i32, max: i32) {
    let c = (*v).clamp(min, max);
    if c != *v {
        fixes.push(format!("{path} clamped {} -> {c}", *v));
        *v = c;
    }
}

fn clamp_opt(fixes: &mut Vec<String>, path: &str, v: &mut Option<i32>, min: i32, max: i32) {
    if let Some(x) = v.as_mut() {
        clamp(fixes, path, x, min, max);
    }
}

fn truncate(fixes: &mut Vec<String>, path: &str, s: &mut String, max: usize) {
    if s.encode_utf16().count() <= max {
        return;
    }
    let mut units = 0;
    let mut cut = s.len();
    for (i, ch) in s.char_indices() {
        if units + ch.len_utf16() > max {
            cut = i;
            break;
        }
        units += ch.len_utf16();
    }
    s.truncate(cut);
    fixes.push(format!("{path} truncated to {max} characters"));
}

fn angle(fixes: &mut Vec<String>, path: &str, v: &mut i32) {
    let a = v.rem_euclid(360);
    if a != *v {
        fixes.push(format!("{path} wrapped {} -> {a}", *v));
        *v = a;
    }
}

macro_rules! fix_box {
    ($fixes:expr, $p:expr, $n:expr) => {
        clamp_opt($fixes, &format!("{}.padTop", $p), &mut $n.pad_top, 0, PADDING_MAX);
        clamp_opt($fixes, &format!("{}.padBottom", $p), &mut $n.pad_bottom, 0, PADDING_MAX);
        clamp_opt($fixes, &format!("{}.padStart", $p), &mut $n.pad_start, 0, PADDING_MAX);
        clamp_opt($fixes, &format!("{}.padEnd", $p), &mut $n.pad_end, 0, PADDING_MAX);
        if let Some(g) = $n.gradient.as_mut() {
            angle($fixes, &format!("{}.gradient.angle", $p), &mut g.angle);
        }
        clamp($fixes, &format!("{}.borderWidth", $p), &mut $n.border_width, BORDER.0, BORDER.1);
        clamp_opt($fixes, &format!("{}.width", $p), &mut $n.width, BOX.0, BOX.1);
        clamp_opt($fixes, &format!("{}.height", $p), &mut $n.height, BOX.0, BOX.1);
    };
}

fn fix_node(fixes: &mut Vec<String>, node: &mut Node, p: &str) {
    if let Some(children) = node.children_mut() {
        if children.len() > MAX_CHILDREN {
            fixes.push(format!("{p}.children dropped {} extra children", children.len() - MAX_CHILDREN));
            children.truncate(MAX_CHILDREN);
        }
        for (i, c) in children.iter_mut().enumerate() {
            fix_node(fixes, c, &format!("{p}.children[{i}]"));
        }
    }
    match node {
        Node::Column(n) => {
            clamp(fixes, &format!("{p}.padding"), &mut n.padding, 0, PADDING_MAX);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, GAP_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
            fix_box!(fixes, p, n);
        }
        Node::Row(n) => {
            clamp(fixes, &format!("{p}.padding"), &mut n.padding, 0, PADDING_MAX);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, GAP_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
            fix_box!(fixes, p, n);
        }
        Node::Stack(n) => {
            clamp(fixes, &format!("{p}.padding"), &mut n.padding, 0, PADDING_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
            fix_box!(fixes, p, n);
        }
        Node::Spacer(n) => clamp_opt(fixes, &format!("{p}.size"), &mut n.size, 0, SPACER_MAX),
        Node::Text(n) => {
            truncate(fixes, &format!("{p}.value"), &mut n.value, TEXT_MAX_LEN);
            clamp(fixes, &format!("{p}.maxLines"), &mut n.max_lines, MAX_LINES.0, MAX_LINES.1);
            clamp_opt(fixes, &format!("{p}.size"), &mut n.size, TEXT_SIZE.0, TEXT_SIZE.1);
        }
        Node::Icon(n) => clamp(fixes, &format!("{p}.size"), &mut n.size, ICON.0, ICON.1),
        Node::Progress(n) => {
            if let Ok(lit) = n.value.trim().parse::<f64>() {
                if lit.is_finite() && !(0.0..=1.0).contains(&lit) {
                    let c = lit.clamp(0.0, 1.0);
                    fixes.push(format!("{p}.value clamped {lit} -> {c}"));
                    n.value = format!("{c:.1}");
                }
            }
            clamp(fixes, &format!("{p}.size"), &mut n.size, RING.0, RING.1);
            clamp(fixes, &format!("{p}.thickness"), &mut n.thickness, THICKNESS.0, THICKNESS.1);
            clamp(fixes, &format!("{p}.segments"), &mut n.segments, 0, SEGMENTS_MAX);
        }
        Node::Shape(n) => {
            clamp(fixes, &format!("{p}.size"), &mut n.size, SHAPE_SIZE.0, SHAPE_SIZE.1);
            clamp_opt(fixes, &format!("{p}.width"), &mut n.width, RECT.0, RECT.1);
            clamp_opt(fixes, &format!("{p}.height"), &mut n.height, RECT.0, RECT.1);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
        }
        Node::Chart(n) => {
            if n.values.len() > CHART_VALUES.1 {
                fixes.push(format!("{p}.values dropped {} extra values", n.values.len() - CHART_VALUES.1));
                n.values.truncate(CHART_VALUES.1);
            }
            if n.values.iter().any(|v| v.is_finite() && *v < 0.0) {
                fixes.push(format!("{p}.values negative values set to 0"));
                for v in n.values.iter_mut() {
                    if v.is_finite() && *v < 0.0 {
                        *v = 0.0;
                    }
                }
            }
            if let Some(h) = n.highlight {
                if h < 0 || h as usize >= n.values.len() {
                    fixes.push(format!("{p}.highlight removed (no such value)"));
                    n.highlight = None;
                }
            }
            clamp(fixes, &format!("{p}.height"), &mut n.height, CHART_SIZE.0, CHART_SIZE.1);
            clamp_opt(fixes, &format!("{p}.width"), &mut n.width, CHART_SIZE.0, BOX.1);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, CHART_GAP_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, CHART_RADIUS_MAX);
            clamp(fixes, &format!("{p}.thickness"), &mut n.thickness, LINE.0, LINE.1);
        }
        Node::Grid(n) => {
            clamp(fixes, &format!("{p}.rows"), &mut n.rows, 1, GRID_ROWS_MAX);
            clamp(fixes, &format!("{p}.cols"), &mut n.cols, 1, GRID_COLS_MAX);
            let cells = (n.rows * n.cols) as usize;
            if let Some(vs) = n.values.as_mut() {
                if vs.len() > cells {
                    fixes.push(format!("{p}.values dropped {} extra values", vs.len() - cells));
                    vs.truncate(cells);
                }
                if vs.iter().any(|v| v.is_finite() && !(0.0..=1.0).contains(v)) {
                    fixes.push(format!("{p}.values clamped to 0..1"));
                    for v in vs.iter_mut() {
                        if v.is_finite() {
                            *v = v.clamp(0.0, 1.0);
                        }
                    }
                }
            }
            clamp(fixes, &format!("{p}.cell"), &mut n.cell, CELL.0, CELL.1);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, CELL_GAP_MAX);
        }
        Node::Dotmatrix(n) => {
            truncate(fixes, &format!("{p}.value"), &mut n.value, DOTMATRIX_MAX_LEN);
            clamp(fixes, &format!("{p}.dot"), &mut n.dot, DOT.0, DOT.1);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, DOT_GAP_MAX);
        }
        Node::Clock(n) => clamp(fixes, &format!("{p}.size"), &mut n.size, CLOCK.0, CLOCK.1),
        Node::Game(n) => {
            clamp(fixes, &format!("{p}.cols"), &mut n.cols, GAME_COLS.0, GAME_COLS.1);
            clamp(fixes, &format!("{p}.rows"), &mut n.rows, GAME_ROWS.0, GAME_ROWS.1);
            clamp(fixes, &format!("{p}.cell"), &mut n.cell, CELL.0, CELL.1);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, CELL_GAP_MAX);
            clamp(fixes, &format!("{p}.speed"), &mut n.speed, GAME_SPEED.0, GAME_SPEED.1);
        }
        Node::Html(n) => {
            clamp_opt(fixes, &format!("{p}.height"), &mut n.height, BOX.0, BOX.1);
            if let Some(l) = &mut n.label {
                truncate(fixes, &format!("{p}.label"), l, LABEL_MAX_LEN);
            }
        }
        Node::Image(n) => {
            clamp_opt(fixes, &format!("{p}.width"), &mut n.width, BOX.0, BOX.1);
            clamp_opt(fixes, &format!("{p}.height"), &mut n.height, BOX.0, BOX.1);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
            clamp(fixes, &format!("{p}.blur"), &mut n.blur, 0, BLUR_MAX);
        }
    }
}
