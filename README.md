# DotSpec

DotSpec describes a home-screen widget as a small JSON document and draws it natively on
Android (Jetpack Glance) and iOS (SwiftUI and WidgetKit). A spec is data, never code: a layout
tree, a theme and a few whitelisted data sources, so it is safe to download, store, share or
generate with a model, and every platform renders the same file the same way.

```json
{
  "v": 1,
  "size": "small",
  "theme": { "bg": "#1B1035", "fg": "#FFFFFF", "accent": "#FFC857", "muted": "#9F8FD0" },
  "data": { "ny": { "source": "countdown", "to": "2027-01-01", "label": "New Year" } },
  "root": {
    "type": "column", "padding": 16,
    "children": [
      { "type": "icon", "name": "sparkle", "size": 22, "color": "accent" },
      { "type": "spacer" },
      { "type": "text", "value": "{{ny.days}}", "style": "display" },
      { "type": "text", "value": "days to {{ny.label}}", "style": "caption", "color": "muted" }
    ]
  }
}
```

The format is defined in [SPEC.md](SPEC.md) and in the generated JSON Schemas,
[schema/dotspec.v1.schema.json](schema/dotspec.v1.schema.json) and
[schema/dotspec.v2.schema.json](schema/dotspec.v2.schema.json) and
[schema/dotspec.v3.schema.json](schema/dotspec.v3.schema.json). Version 2 adds bar, line and
area charts, arc gauges and segmented progress, dot grids and heatmaps, dot-matrix text, live
analog clocks, pictures supplied by your app, gradients, borders, pill shapes, per-side
padding, fixed box sizes, and text weight, size and strike-through. Version 3 adds games
described as rules (things, a player, spawns, hits and value rules like "at score 10, go
faster"), tap actions (open the widget, show a details sheet, open another app) and an `html`
node that runs a small offline page inside the host app. `DotSpecEdits` changes a spec with
small checked operations, and `Support.of` reports what works on Android and iOS. There are 37
sample widgets in [samples/](samples/), 11 of them v2 and 6 of them v3.

## What is in this repo

| Path | What it is |
| --- | --- |
| `kotlin/dotspec-core` | Kotlin Multiplatform (JVM, Android, iOS): model, strict parser, validator, auto-fix, binding resolver, JSON Schema generator. The reference implementation. |
| `kotlin/dotspec-compose` | Compose Multiplatform renderer for in-app previews and galleries (Android, desktop, iOS). |
| `android/dotspec-glance` | Android home-screen renderer built on Jetpack Glance, plus a ready-made `DotSpecAppWidget`. |
| `ios/DotSpecKit` | Swift package `DotSpecKit`: model, validator, auto-fix, resolver, `DotSpecView` (SwiftUI) and WidgetKit helpers. The manifest is `Package.swift` at the repo root. |
| `rust` | Rust crate `dotspec`: parser, validator, auto-fix and binding table, for servers. |
| `conformance` | Shared test corpus: invalid specs with the error each must raise, and expected binding output. Every implementation runs it. |
| `android/demo`, `ios/Demo` | Demo apps: a gallery of the samples and home-screen widgets that show them. |

## Quick start

### Android (Glance widget)

Until the libraries are on Maven Central, add this repo as a Git submodule (or a sibling
folder) and include it as a composite build. In your `settings.gradle.kts`:

```kotlin
includeBuild("dotspec")
```

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.ajeshab.dotspec:dotspec-glance:0.1.0")
}
```

Subclass `DotSpecAppWidget`, say where the spec comes from, and register a receiver:

```kotlin
class MyWidget : DotSpecAppWidget() {
    override suspend fun loadSpec(context: Context, id: GlanceId): DotSpec? {
        val json = context.assets.open("my-widget.json").bufferedReader().use { it.readText() }
        val spec = (DotSpecJson.parse(json) as? DotSpecJson.ParseResult.Ok)?.spec ?: return null
        return spec.takeIf { DotSpecValidator.validate(it).isValid }
    }
}

class MyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = MyWidget()
}
```

For v2 `image` nodes, override `image(context, key)` to return a `Bitmap` for each `src` key,
for example a photo the user picked. DotSpec never loads pictures from the network.

Declare the receiver and an `appwidget-provider` in your manifest as for any Glance widget
(see `android/demo`). Clock text ticks on its own; call `MyWidget().updateAll(context)` when
anything else should change.

### iOS (WidgetKit)

In Xcode choose File > Add Package Dependencies and enter
`https://github.com/AjeshAB/dotspec`, or in `Package.swift`:

```swift
.package(url: "https://github.com/AjeshAB/dotspec", branch: "main")
// target dependency: .product(name: "DotSpecKit", package: "dotspec")
```

```swift
import DotSpecKit

struct Provider: TimelineProvider {
    let spec = SpecCatalog.bundled(folder: "specs").first?.spec

    func timeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let entries = DotSpecTimeline.entryDates(for: spec).map {
            Entry(date: $0, spec: spec, device: DeviceSnapshot(now: $0))
        }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
    // placeholder and getSnapshot omitted
}

// In your widget configuration:
StaticConfiguration(kind: "MyWidget", provider: Provider()) { entry in
    DotSpecWidgetView(spec: entry.spec, device: entry.device)
}
.contentMarginsDisabled()
```

Inside your app, `DotSpecView(spec:device:)` draws a spec in any SwiftUI view. Both views take
an `images` closure that maps an image node's `src` key to a SwiftUI `Image`; in Compose,
`DotSpecPreview` takes `images` returning an `ImageBitmap`.

### Server (Rust)

```toml
[dependencies]
dotspec = { git = "https://github.com/AjeshAB/dotspec" }
```

```rust
let report = dotspec::validate_json(&body);
if !report.is_valid() {
    // report.issues has a path, a code and a readable message for each problem
}
```

### Validate from Kotlin or Swift

```kotlin
val result = DotSpecValidator.validate(jsonText)
result.errors.forEach { println(it) }   // each issue has a path, a code and a readable message
```

```swift
let (spec, result) = DotSpecValidator.validate(json: data)
```

### Auto-fix

Every implementation can repair small, unambiguous problems before validating, so a
nearly-right answer from an AI model does not cost a retry: numbers outside their range are
clamped, over-long text is cut to the limit and extra children are dropped. Anything else is
left for the validator to report.

```kotlin
val (fixed, fixes) = DotSpecAutoFix.fix(spec)
```

```swift
let result = DotSpecAutoFix.fix(json: data)   // result.json, result.fixes
```

The Swift version works on the JSON (DotSpec is Decodable only on Swift) and returns the
input bytes unchanged when there is nothing to fix.

## Building and testing

```sh
./gradlew :dotspec-core:jvmTest        # validator, resolver, samples and conformance
./gradlew :dotspec-core:generateJsonSchema   # rewrites the schemas in schema/
./gradlew :dotspec-compose:desktopTest # renders every sample to PNG under build/goldens
(cd rust && cargo test)                # Rust validator on the same corpus
swift test                             # Swift validator, auto-fix and resolver (macOS)
```

The Android modules (`dotspec-glance`, `demo-android`) are included only when an Android SDK
is found (`ANDROID_HOME` or `local.properties`). Then:

```sh
./gradlew :demo-android:installDebug
```

For the iOS demo, install [XcodeGen](https://github.com/yonaskolb/XcodeGen) and run
`cd ios/Demo && xcodegen && open DotSpecDemo.xcodeproj`.

CI runs all of these on every push (`.github/workflows/ci.yml`).

## Versioning

The JSON format and the libraries are versioned separately. A spec carries `"v": 1`. Parsers
are strict, so v1 is frozen: any new field, node type or binding goes into v2, and libraries
keep reading v1 after that. See [SPEC.md](SPEC.md#versioning). The libraries follow semantic
versioning from 0.1.0; before 1.0 their APIs may still change.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Changes to the format need a schema update, a
conformance case, and matching changes in every implementation.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
