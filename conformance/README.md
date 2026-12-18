# Conformance corpus

Every DotSpec implementation runs these files in its test suite, so the Kotlin, Swift and Rust
code agree on what is valid and on what a spec shows.

| File | What each implementation checks |
| --- | --- |
| `../samples/*.json` | Every sample parses and validates with no errors, and its `v` is the lowest version it needs. |
| `invalid.json` | Each case fails validation with at least one error whose code is `expect`. |
| `resolve.json` | With the given time, zone and device data, each template resolves to `text` exactly, each progress value to `fraction` within 0.001, and each icon reference to `icon`. |

Where they run:

- Kotlin: `kotlin/dotspec-core/src/jvmTest` (`SamplesAndConformanceTest`, `ResolveConformanceTest`)
- Swift: `ios/DotSpecKit/Tests/DotSpecKitTests` (`ConformanceTests`, `ResolveConformanceTests`)
- Rust: `rust/tests/conformance.rs` (samples and `invalid.json`)

When you fix a disagreement between implementations or add to the format, add a case here
first, then make every implementation pass it.
