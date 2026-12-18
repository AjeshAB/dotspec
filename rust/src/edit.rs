//! Small, checked edits to a spec (`{"ops": [...]}`), as builder UIs and AI makers send them.
//! Mirrors DotSpecEdits.kt: same paths, same errors (code `edit`), and the result is validated.
//!
//! ```
//! let spec = r#"{"v":3,"size":"small","root":{"type":"text","value":"Hi"}}"#;
//! let out = dotspec::edit::apply_batch(spec, r##"{"ops":[{"op":"set","path":"$.theme.accent","value":"#22CC88"}]}"##);
//! assert!(out.ok());
//! ```

use crate::validate::{validate_json, Issue, Severity};
use regex::Regex;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::sync::LazyLock;

pub const MAX_OPS: usize = 64;

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum EditKind {
    Set,
    Add,
    Remove,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct EditOp {
    pub op: EditKind,
    pub path: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub value: Option<Value>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct EditBatch {
    pub ops: Vec<EditOp>,
}

#[derive(Debug, Clone)]
pub struct EditResult {
    pub json: Option<String>,
    pub issues: Vec<Issue>,
}

impl EditResult {
    pub fn ok(&self) -> bool {
        self.json.is_some() && !self.issues.iter().any(|i| i.severity == Severity::Error)
    }
    fn fail(path: impl Into<String>, message: impl Into<String>, code: &'static str) -> Self {
        EditResult { json: None, issues: vec![Issue { path: path.into(), code, message: message.into(), severity: Severity::Error }] }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Step {
    Key(String),
    Index(usize),
}

static STEP: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^(?:\.([A-Za-z_][A-Za-z0-9_]*)|\[(\d{1,4})\])").unwrap());

/// Splits `$.a.b[2].c` into steps; None when the path is not in that form.
pub fn parse_path(path: &str) -> Option<Vec<Step>> {
    let mut rest = path.strip_prefix('$')?;
    let mut out = Vec::new();
    while !rest.is_empty() {
        let m = STEP.captures(rest)?;
        if let Some(k) = m.get(1) {
            out.push(Step::Key(k.as_str().to_string()));
        } else {
            out.push(Step::Index(m.get(2)?.as_str().parse().ok()?));
        }
        rest = &rest[m.get(0)?.end()..];
    }
    Some(out)
}

pub fn apply(spec_json: &str, ops: &[EditOp]) -> EditResult {
    if ops.len() > MAX_OPS {
        return EditResult::fail("$", format!("At most {MAX_OPS} edits at once."), "edit");
    }
    let Ok(mut root) = serde_json::from_str::<Value>(spec_json) else {
        return EditResult::fail("$", "The spec is not JSON.", "parse");
    };
    for (i, op) in ops.iter().enumerate() {
        let Some(steps) = parse_path(&op.path) else {
            return EditResult::fail(format!("ops[{i}].path"), "Paths look like $.root.children[0].color.", "edit");
        };
        if steps.is_empty() && op.op != EditKind::Set {
            return EditResult::fail(format!("ops[{i}].path"), "Only set can replace the whole spec.", "edit");
        }
        if op.op != EditKind::Remove && op.value.is_none() {
            let name = match op.op {
                EditKind::Set => "set",
                EditKind::Add => "add",
                EditKind::Remove => "remove",
            };
            return EditResult::fail(format!("ops[{i}].value"), format!("{name} needs a value."), "edit");
        }
        if let Err(e) = edit(&mut root, &steps, op) {
            return EditResult::fail(format!("ops[{i}].path"), e, "edit");
        }
    }
    let text = root.to_string();
    let issues = validate_json(&text).issues;
    EditResult { json: Some(text), issues }
}

pub fn apply_batch(spec_json: &str, batch_json: &str) -> EditResult {
    match serde_json::from_str::<EditBatch>(batch_json) {
        Ok(b) => apply(spec_json, &b.ops),
        Err(_) => EditResult::fail(
            "ops",
            r##"Edits look like {"ops": [{"op": "set", "path": "$.theme.accent", "value": "#FF4D2E"}]}."##,
            "edit",
        ),
    }
}

fn edit(node: &mut Value, steps: &[Step], op: &EditOp) -> Result<(), String> {
    let value = || op.value.clone().unwrap_or(Value::Null);
    let Some((head, rest)) = steps.split_first() else {
        *node = value();
        return Ok(());
    };
    let last = rest.is_empty();
    match head {
        Step::Key(name) => {
            let obj = node.as_object_mut().ok_or_else(|| format!("{name} is not inside an object."))?;
            if last {
                match op.op {
                    EditKind::Set => {
                        obj.insert(name.clone(), value());
                    }
                    EditKind::Remove => {
                        obj.remove(name).ok_or_else(|| format!("There is no {name} to remove."))?;
                    }
                    EditKind::Add => {
                        let entry = obj.entry(name.clone()).or_insert_with(|| Value::Array(vec![]));
                        entry.as_array_mut().ok_or_else(|| format!("{name} is not a list."))?.push(value());
                    }
                }
                Ok(())
            } else {
                if !obj.contains_key(name) {
                    if matches!(rest[0], Step::Key(_)) && op.op == EditKind::Set {
                        obj.insert(name.clone(), Value::Object(Default::default()));
                    } else {
                        return Err(format!("There is no {name}."));
                    }
                }
                edit(obj.get_mut(name).unwrap(), rest, op)
            }
        }
        Step::Index(i) => {
            let i = *i;
            let list = node.as_array_mut().ok_or_else(|| format!("[{i}] is not inside a list."))?;
            if last {
                match op.op {
                    EditKind::Set => *list.get_mut(i).ok_or_else(|| format!("There is no item {i}."))? = value(),
                    EditKind::Remove => {
                        if i >= list.len() {
                            return Err(format!("There is no item {i}."));
                        }
                        list.remove(i);
                    }
                    EditKind::Add => {
                        if i > list.len() {
                            return Err(format!("Item {i} is past the end."));
                        }
                        list.insert(i, value());
                    }
                }
                Ok(())
            } else {
                let child = list.get_mut(i).ok_or_else(|| format!("There is no item {i}."))?;
                edit(child, rest, op)
            }
        }
    }
}
