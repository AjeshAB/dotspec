//! Which DotSpec version a spec needs. Mirrors Versions.kt.

use crate::bindings;
use crate::model::*;

/// One use of a v2 feature: where it is and what it is.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Feature {
    pub path: String,
    pub what: String,
}

/// Every v2 feature the spec uses, in tree order. Empty means v1 is enough.
pub fn v2_features(spec: &DotSpec) -> Vec<Feature> {
    let mut out = Vec::new();
    visit(&spec.root, "$.root", &mut out);
    if spec.theme.pill {
        out.push(Feature { path: "$.theme.pill".into(), what: "pill".into() });
    }
    out
}

fn visit(node: &Node, path: &str, out: &mut Vec<Feature>) {
    fn f(out: &mut Vec<Feature>, path: &str, field: &str, what: &str) {
        out.push(Feature { path: format!("{path}.{field}"), what: what.into() });
    }
    let whole = |what: &str| Feature { path: path.to_string(), what: what.into() };
    match node {
        Node::Chart(_) => out.push(whole("chart nodes")),
        Node::Grid(_) => out.push(whole("grid nodes")),
        Node::Dotmatrix(_) => out.push(whole("dotmatrix nodes")),
        Node::Clock(_) => out.push(whole("clock nodes")),
        Node::Game(_) => out.push(whole("game nodes")),
        Node::Image(_) => out.push(whole("image nodes")),
        Node::Text(n) => {
            if n.weight.is_some() {
                f(out, path, "weight", "weight");
            }
            if n.size.is_some() {
                f(out, path, "size", "size");
            }
            if n.strike {
                f(out, path, "strike", "strike");
            }
        }
        Node::Icon(n) => {
            if bindings::single(&n.name).is_none() && ICON_NAMES_V2.contains(&n.name.as_str()) {
                f(out, path, "name", &format!("the icon \"{}\"", n.name));
            }
        }
        Node::Progress(n) => {
            if n.kind == ProgressKind::Arc {
                f(out, path, "kind", "arc progress");
            }
            if n.segments != 0 {
                f(out, path, "segments", "segments");
            }
        }
        _ => {}
    }
    if let Some(c) = node.container() {
        for (name, v) in c.pads {
            if v.is_some() {
                out.push(Feature { path: format!("{path}.{name}"), what: name.into() });
            }
        }
        if c.gradient.is_some() {
            f(out, path, "gradient", "gradient");
        }
        if c.border.is_some() {
            f(out, path, "border", "border");
        }
        if c.border_width != 1 {
            f(out, path, "borderWidth", "borderWidth");
        }
        if c.pill {
            f(out, path, "pill", "pill");
        }
        if c.width.is_some() {
            f(out, path, "width", "width");
        }
        if c.height.is_some() {
            f(out, path, "height", "height");
        }
        for (i, child) in c.children.iter().enumerate() {
            visit(child, &format!("{path}.children[{i}]"), out);
        }
    }
}

/// Every v3 feature the spec uses, in tree order (game rules, html nodes, tap actions).
pub fn v3_features(spec: &DotSpec) -> Vec<Feature> {
    fn visit(node: &Node, path: &str, out: &mut Vec<Feature>) {
        if let Node::Game(g) = node {
            if g.rules.is_some() {
                out.push(Feature { path: format!("{path}.rules"), what: "game rules".into() });
            }
        }
        if matches!(node, Node::Html(_)) {
            out.push(Feature { path: path.to_string(), what: "html nodes".into() });
        }
        if let Some(c) = node.container() {
            if c.tap.is_some() {
                out.push(Feature { path: format!("{path}.tap"), what: "tap actions".into() });
            }
            for (i, child) in c.children.iter().enumerate() {
                visit(child, &format!("{path}.children[{i}]"), out);
            }
        }
    }
    let mut out = Vec::new();
    if spec.tap.is_some() {
        out.push(Feature { path: "$.tap".into(), what: "tap actions".into() });
    }
    visit(&spec.root, "$.root", &mut out);
    out
}

/// The lowest version that can describe this spec.
pub fn required(spec: &DotSpec) -> i32 {
    if !v3_features(spec).is_empty() {
        return 3;
    }
    if !v2_features(spec).is_empty() {
        return 2;
    }
    let mut count = 0usize;
    spec.root.walk(1, &mut |_, _| count += 1);
    if count > crate::validate::limits::MAX_NODES {
        2
    } else {
        1
    }
}

/// Characters the 5x7 dot-matrix font can draw (DotMatrixFont.kt). Letters in either case.
pub fn dotmatrix_supports(c: char) -> bool {
    let mut up = c.to_uppercase();
    let u = match (up.next(), up.next()) {
        (Some(u), None) => u,
        _ => c,
    };
    u.is_ascii_digit() || u.is_ascii_uppercase() || " :.,'!-+/%?#°".contains(u)
}
