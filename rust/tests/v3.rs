//! v3 additions: edits, the platform report and the html checks.

use dotspec::edit::{apply, apply_batch, parse_path, EditKind, EditOp, Step};
use dotspec::{parse, Support, SupportLevel};
use serde_json::json;

fn sample(name: &str) -> String {
    std::fs::read_to_string(format!("{}/../samples/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap()
}

#[test]
fn paths_parse() {
    assert_eq!(parse_path("$.root.children[2].rules"), Some(vec![
        Step::Key("root".into()),
        Step::Key("children".into()),
        Step::Index(2),
        Step::Key("rules".into()),
    ]));
    assert_eq!(parse_path("$"), Some(vec![]));
    assert_eq!(parse_path("root"), None);
    assert_eq!(parse_path("$.a[x]"), None);
}

#[test]
fn edits_change_a_rule_game() {
    let spec = sample("32-large-rules-snake.json");
    let v = serde_json::from_str::<serde_json::Value>(&spec).unwrap();
    // Find the game node's path.
    let path = find_game(&v["root"], "$.root".into()).expect("a game node");
    let out = apply(&spec, &[
        EditOp { op: EditKind::Set, path: format!("{path}.rules.lives"), value: Some(json!(3)) },
        EditOp { op: EditKind::Add, path: format!("{path}.rules.when"), value: Some(json!({"value": "score", "at": 10, "speed": 7})) },
    ]);
    assert!(out.ok(), "{:?}", out.issues);
    let after: serde_json::Value = serde_json::from_str(out.json.as_ref().unwrap()).unwrap();
    let game = pointer(&after, &path);
    assert_eq!(game["rules"]["lives"], json!(3));
    assert_eq!(game["rules"]["when"].as_array().unwrap().last().unwrap()["speed"], json!(7));

    let bad = apply(&spec, &[EditOp { op: EditKind::Set, path: format!("{path}.rules.lives"), value: Some(json!(99)) }]);
    assert!(!bad.ok());
    assert!(bad.issues.iter().any(|i| i.code == "range"));

    let missing = apply(&spec, &[EditOp { op: EditKind::Remove, path: "$.nothing".into(), value: None }]);
    assert_eq!(missing.issues[0].code, "edit");
    assert!(missing.json.is_none());
}

#[test]
fn batch_json() {
    let spec = r#"{"v":3,"size":"small","root":{"type":"text","value":"Hi"}}"#;
    assert!(apply_batch(spec, r##"{"ops":[{"op":"set","path":"$.theme.accent","value":"#22CC88"}]}"##).ok());
    assert_eq!(apply_batch(spec, "{}").issues[0].code, "edit");
}

#[test]
fn support_report() {
    let html = parse(&sample("37-medium-html-page.json")).unwrap();
    let s = Support::of(&html);
    assert_eq!(s.android.home, SupportLevel::Snapshot);
    assert_eq!(s.ios.app, SupportLevel::Live);

    let game = parse(&sample("32-large-rules-snake.json")).unwrap();
    assert_eq!(Support::of(&game).ios.home, SupportLevel::Turns);

    let android_only = parse(
        r#"{"v":3,"size":"small","tap":{"do":"app","title":"Maps","android":"com.google.android.apps.maps"},"root":{"type":"text","value":"Go"}}"#,
    )
    .unwrap();
    let s = Support::of(&android_only);
    assert!(s.android.full);
    assert!(!s.ios.full);
}

#[test]
fn html_rules() {
    let page = |html: &str, js: &str| {
        let spec = json!({"v": 3, "size": "small", "root": {"type": "html", "html": html, "js": js}});
        dotspec::validate_json(&spec.to_string())
    };
    assert!(page("<p>Hi</p>", "// a comment\nvar x = 1;").is_valid());
    assert!(!page("<script>alert(1)</script>", "").is_valid());
    assert!(!page("<p>Hi</p>", "fetch('x')").is_valid());
    assert!(!page("<img src=\"//evil\">", "").is_valid());
}

fn find_game(v: &serde_json::Value, path: String) -> Option<String> {
    if v["type"] == "game" {
        return Some(path);
    }
    v["children"].as_array()?.iter().enumerate().find_map(|(i, c)| find_game(c, format!("{path}.children[{i}]")))
}

fn pointer<'a>(v: &'a serde_json::Value, path: &str) -> &'a serde_json::Value {
    let mut cur = v;
    for step in parse_path(path).unwrap() {
        cur = match step {
            Step::Key(k) => &cur[k.as_str()],
            Step::Index(i) => &cur[i],
        };
    }
    cur
}
