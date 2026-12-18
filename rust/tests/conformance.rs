//! The Rust validator must agree with the Kotlin and Swift ones on the shared files:
//! every sample in samples/ is valid with no warnings, and every case in
//! conformance/invalid.json fails with its expected issue code.

use dotspec::{self, Severity};
use std::path::PathBuf;

fn repo() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR")).parent().unwrap().to_path_buf()
}

#[test]
fn samples_are_valid_and_round_trip() {
    let mut n = 0;
    let mut paths: Vec<_> = std::fs::read_dir(repo().join("samples")).unwrap().map(|e| e.unwrap().path()).collect();
    paths.sort();
    for path in paths.into_iter().filter(|p| p.extension().is_some_and(|e| e == "json")) {
        n += 1;
        let name = path.file_name().unwrap().to_string_lossy().to_string();
        let text = std::fs::read_to_string(&path).unwrap();
        let spec = dotspec::parse(&text).unwrap_or_else(|e| panic!("{name}: {e}"));
        let report = dotspec::validate(&spec);
        assert!(report.issues.is_empty(), "{name}: {:?}", report.issues);
        assert!(name.contains(spec.size.as_str()), "{name}: size {:?} not in file name", spec.size);
        // Round trip: encode and parse again gives the same spec.
        let again = dotspec::parse(&serde_json::to_string(&spec).unwrap()).unwrap();
        assert_eq!(spec, again, "{name} round trip");
    }
    assert!(n >= 31, "expected at least 31 samples, found {n}");
}

#[test]
fn conformance_cases_fail_with_expected_code() {
    let text = std::fs::read_to_string(repo().join("conformance/invalid.json")).unwrap();
    let cases: Vec<serde_json::Value> = serde_json::from_str(&text).unwrap();
    assert!(cases.len() >= 45);
    let mut failures = Vec::new();
    for case in &cases {
        let name = case["name"].as_str().unwrap();
        let expect = case["expect"].as_str().unwrap();
        let report = dotspec::validate_json(&case["spec"].to_string());
        let codes: Vec<&str> = report.issues.iter().filter(|i| i.severity == Severity::Error).map(|i| i.code).collect();
        if !codes.contains(&expect) {
            failures.push(format!("{name}: expected {expect}, got {codes:?} {:?}", report.issues));
        }
    }
    assert!(failures.is_empty(), "\n{}", failures.join("\n"));
}

#[test]
fn autofix_repairs_ranges() {
    let json = r#"{"v":1,"size":"small","root":{"type":"column","padding":99,"children":[
        {"type":"text","value":"hi","maxLines":9},{"type":"progress","value":"1.7","size":500}]}}"#;
    let spec = dotspec::parse(json).unwrap();
    assert!(!dotspec::validate(&spec).is_valid());
    let (fixed, fixes) = dotspec::autofix::fix(&spec);
    assert_eq!(fixes.len(), 4, "{fixes:?}");
    assert!(dotspec::validate(&fixed).is_valid(), "{:?}", dotspec::validate(&fixed).issues);
}

#[test]
fn autofix_moves_v1_up_when_it_uses_v2() {
    let json = r#"{"v":1,"size":"small","root":{"type":"column","children":[{"type":"icon","name":"play"}]}}"#;
    let spec = dotspec::parse(json).unwrap();
    assert!(!dotspec::validate(&spec).is_valid());
    let (fixed, fixes) = dotspec::autofix::fix(&spec);
    assert_eq!(fixed.v, 2);
    assert_eq!(fixes, vec!["$.v set to 2".to_string()]);
    assert!(dotspec::validate(&fixed).is_valid());
}

#[test]
fn every_sample_names_the_lowest_version_it_needs() {
    for e in std::fs::read_dir(repo().join("samples")).unwrap() {
        let path = e.unwrap().path();
        if path.extension().is_none_or(|x| x != "json") {
            continue;
        }
        let spec = dotspec::parse(&std::fs::read_to_string(&path).unwrap()).unwrap();
        assert_eq!(dotspec::versions::required(&spec), spec.v, "{}", path.display());
    }
}
