//! DotWidget for Rust, the server side of the engine. Widgets are JavaScript (see `js/dotwidget.js`);
//! their render(ctx) produces the small view tree this crate parses and validates.
//!
//! - `validate*`: strict parsing and validation of a drawn tree (versions 1 to 3).
//! - `js` (feature `js`, on by default): runs a widget's source in QuickJS, reads what it says
//!   about itself, draws every size with sample data and validates each tree, so a server can
//!   check a widget before it stores or serves it. It also converts old JSON widgets to
//!   JavaScript.
//!
//! The Kotlin module `kotlin/dotwidget-core` is the reference implementation; this crate passes
//! the same `conformance/invalid.json` (see `tests/conformance.rs`).
//!
//! ```
//! let report = dotwidget_engine::validate_json(r#"{"v":1,"size":"small","root":{"type":"text","value":"{{time.hm}}"}}"#);
//! assert!(report.is_valid());
//! ```

pub mod bindings;
#[cfg(feature = "js")]
pub mod js;
pub mod model;
pub mod support;
pub mod validate;
pub mod versions;

pub use model::DotWidgetSpec;
pub use support::{PlatformSupport, Support, SupportLevel};
pub use validate::{parse, validate, validate_json, validate_value, Issue, Report, Severity};
