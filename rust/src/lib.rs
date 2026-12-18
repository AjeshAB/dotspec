//! DotSpec (v1, v2 and v3) for Rust: strict parsing, validation, auto-fix, the binding table,
//! checked edits (`edit`), the html sandbox rules (`html`) and the platform report (`support`).
//!
//! Use it on a server to check specs before you store or serve them. The Kotlin module
//! `kotlin/dotspec-core` is the reference implementation; this crate passes the same
//! `samples/` and `conformance/invalid.json` files (see `tests/conformance.rs`).
//!
//! ```
//! let report = dotspec::validate_json(r#"{"v":1,"size":"small","root":{"type":"text","value":"{{time.hm}}"}}"#);
//! assert!(report.is_valid());
//! ```

pub mod autofix;
pub mod bindings;
pub mod edit;
mod games;
pub mod html;
pub mod model;
pub mod support;
pub mod validate;
pub mod versions;

pub use model::DotSpec;
pub use support::{PlatformSupport, Support, SupportLevel};
pub use validate::{parse, validate, validate_json, validate_value, Issue, Report, Severity};
