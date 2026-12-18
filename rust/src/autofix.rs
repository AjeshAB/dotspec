//! Repairs small, unambiguous problems in generated or hand-written specs (out-of-range numbers, long text, too many
//! children) so a nearly-right answer does not cost a retry. Mirrors AutoFix.kt.

use crate::model::*;
use crate::validate::limits::*;

pub fn fix(spec: &DotSpec) -> (DotSpec, Vec<String>) {
    let mut fixes = Vec::new();
    let mut out = spec.clone();
    if out.v != VERSION {
        fixes.push(format!("$.v set to {VERSION}"));
        out.v = VERSION;
    }
    clamp(&mut fixes, "$.theme.radius", &mut out.theme.radius, 0, RADIUS_MAX);
    fix_node(&mut fixes, &mut out.root, "$.root");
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
        }
        Node::Row(n) => {
            clamp(fixes, &format!("{p}.padding"), &mut n.padding, 0, PADDING_MAX);
            clamp(fixes, &format!("{p}.gap"), &mut n.gap, 0, GAP_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
        }
        Node::Stack(n) => {
            clamp(fixes, &format!("{p}.padding"), &mut n.padding, 0, PADDING_MAX);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
        }
        Node::Spacer(n) => clamp_opt(fixes, &format!("{p}.size"), &mut n.size, 0, SPACER_MAX),
        Node::Text(n) => {
            truncate(fixes, &format!("{p}.value"), &mut n.value, TEXT_MAX_LEN);
            clamp(fixes, &format!("{p}.maxLines"), &mut n.max_lines, MAX_LINES.0, MAX_LINES.1);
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
        }
        Node::Shape(n) => {
            clamp(fixes, &format!("{p}.size"), &mut n.size, SHAPE_SIZE.0, SHAPE_SIZE.1);
            clamp_opt(fixes, &format!("{p}.width"), &mut n.width, RECT.0, RECT.1);
            clamp_opt(fixes, &format!("{p}.height"), &mut n.height, RECT.0, RECT.1);
            clamp(fixes, &format!("{p}.radius"), &mut n.radius, 0, RADIUS_MAX);
        }
    }
}
