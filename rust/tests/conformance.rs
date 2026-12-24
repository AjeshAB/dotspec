//! The Rust validator must agree with the Kotlin and Swift ones on the shared files: every case
//! in conformance/invalid.json fails with its expected issue code, every JavaScript sample in
//! samples/ draws valid trees, and old JSON widgets convert to JavaScript.

use dotwidget_engine::{self, Severity};
use std::path::PathBuf;

fn repo() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).parent().unwrap().to_path_buf()
}

fn files(dir: &str, ext: &str) -> Vec<PathBuf> {
    let mut paths: Vec<_> = std::fs::read_dir(repo().join(dir)).unwrap().map(|e| e.unwrap().path()).collect();
    paths.sort();
    paths.into_iter().filter(|p| p.extension().is_some_and(|e| e == ext)).collect()
}

#[test]
fn conformance_cases_fail_with_expected_code() {
    let text = std::fs::read_to_string(repo().join("conformance/invalid.json")).unwrap();
    let cases: Vec<serde_json::Value> = serde_json::from_str(&text).unwrap();
    assert!(cases.len() >= 60);
    let mut failures = Vec::new();
    for case in &cases {
        let name = case["name"].as_str().unwrap();
        let expect = case["expect"].as_str().unwrap();
        let report = dotwidget_engine::validate_json(&case["spec"].to_string());
        let codes: Vec<&str> = report.issues.iter().filter(|i| i.severity == Severity::Error).map(|i| i.code).collect();
        if !codes.contains(&expect) {
            failures.push(format!("{name}: expected {expect}, got {codes:?} {:?}", report.issues));
        }
    }
    assert!(failures.is_empty(), "\n{}", failures.join("\n"));
}

#[test]
fn old_json_widgets_without_games_or_pages_still_validate() {
    for path in files("conformance/legacy", "json") {
        let text = std::fs::read_to_string(&path).unwrap();
        if text.contains("\"game\"") || text.contains("\"html\"") {
            continue;
        }
        let report = dotwidget_engine::validate_json(&text);
        assert!(report.is_valid(), "{}: {:?}", path.display(), report.issues);
    }
}

#[cfg(feature = "js")]
#[test]
fn every_js_sample_checks_clean() {
    let samples = files("samples", "js");
    assert_eq!(samples.len(), 45);
    let mut problems = Vec::new();
    for path in samples {
        let name = path.file_name().unwrap().to_string_lossy().to_string();
        let r = dotwidget_engine::js::check(&std::fs::read_to_string(&path).unwrap());
        problems.extend(r.problems.iter().map(|p| format!("{name}: {p}")));
        problems.extend(r.warnings.iter().map(|p| format!("{name} warning: {p}")));
        assert!(!r.trees.is_empty(), "{name}: no trees");
        assert!(r.sizes.iter().any(|s| name.contains(&format!("-{s}-"))), "{name}: doesn't list its own size");
        for t in &r.trees {
            let again = dotwidget_engine::parse(&serde_json::to_string(t).unwrap()).unwrap();
            assert_eq!(t, &again, "{name} round trip");
        }
    }
    assert!(problems.is_empty(), "\n{}", problems.join("\n"));
}

#[cfg(feature = "js")]
#[test]
fn old_json_widgets_convert_to_js_that_checks_clean() {
    for path in files("conformance/legacy", "json") {
        let name = path.file_name().unwrap().to_string_lossy().to_string();
        let (source, notes) = dotwidget_engine::js::to_js(&std::fs::read_to_string(&path).unwrap(), &name).unwrap();
        let r = dotwidget_engine::js::check(&source);
        assert!(r.problems.is_empty(), "{name}: {:?}\n{source}", r.problems);
        let text = std::fs::read_to_string(&path).unwrap();
        assert_eq!(!notes.is_empty(), text.contains("\"game\"") || text.contains("\"html\""), "{name}: {notes:?}");
    }
}

#[cfg(feature = "js")]
#[test]
fn broken_and_runaway_widgets_are_reported() {
    let r = dotwidget_engine::js::check("widget({");
    assert!(r.problems[0].contains("failed to load"), "{:?}", r.problems);
    let r = dotwidget_engine::js::check("widget({ render() { for (;;) {} } });");
    assert!(r.problems.iter().any(|p| p.contains("too long")), "{:?}", r.problems);
    let r = dotwidget_engine::js::check("widget({ render() { const a = []; for (;;) a.push(new Array(100000).fill(1)); } });");
    assert!(!r.problems.is_empty());
    let r = dotwidget_engine::js::check("widget({ sizes: [\"small\"], render() { return Column(Text(\"ok\")); } });");
    assert!(r.problems.is_empty(), "{:?}", r.problems);
}

#[cfg(feature = "js")]
#[test]
fn inspect_reads_params_and_uses() {
    let info = dotwidget_engine::js::inspect(&std::fs::read_to_string(repo().join("samples/40-medium-countdown.js")).unwrap()).unwrap();
    assert_eq!(info["params"][1]["type"], "date");
    let info = dotwidget_engine::js::inspect(&std::fs::read_to_string(repo().join("samples/38-large-phone-status.js")).unwrap()).unwrap();
    assert!(info["uses"].as_array().unwrap().iter().any(|u| u == "battery"));
}
