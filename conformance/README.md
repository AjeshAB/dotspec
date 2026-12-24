# Conformance corpus

Every DotWidget implementation runs these files in its test suite, so the Kotlin, Swift and Rust
code agree on what is valid and on what a spec shows.

| File | What each implementation checks |
| --- | --- |
| `../samples/*.js` | Every JavaScript sample draws a valid tree at every size it lists, light and dark, and its taps run. |
| `legacy/*.json` | The old JSON samples: trees without games or html pages still validate, and each converts to JavaScript that draws (Kotlin also checks the text is the same). |
| `invalid.json` | Each case fails validation with at least one error whose code is `expect`. |
| `resolve.json` | With the given time, zone and device data, each template resolves to `text` exactly, each progress value to `fraction` within 0.001, and each icon reference to `icon`. |

Where they run:

- Kotlin: `kotlin/dotwidget-core/src/jvmTest` (`ConformanceTest`, `ResolveConformanceTest`) and `kotlin/dotwidget-quickjs/src/jvmTest` (`JsWidgetsTest`)
- Swift: `ios/DotWidgetKit/Tests/DotWidgetKitTests` (`ConformanceTests`, `ResolveConformanceTests`, `JSWidgetTests`)
- Rust: `rust/tests/conformance.rs` (samples, legacy conversions and `invalid.json`)
- Node: `js/check.mjs samples/*.js` in CI

When you fix a disagreement between implementations or add to the format, add a case here
first, then make every implementation pass it.
