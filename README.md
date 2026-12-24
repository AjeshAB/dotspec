# DotWidget

DotWidget widgets are small JavaScript programs, drawn natively on Android home screens (Jetpack
Glance) and iPhone home screens (SwiftUI and WidgetKit). A widget describes its UI with
Compose-style functions, declares the settings people can change in an editor, the phone data
it reads and the actions its buttons run. The runtime turns what it draws into a small,
validated tree that every platform renders the same way, so home screens never run JavaScript
while they draw.

```js
widget({
  name: "Tally counter",
  sizes: ["small"],
  params: {
    title: Param.text("Glasses of water", { label: "What you count" }),
    color: Param.color("#38BDF8", { label: "Colour" }),
  },
  uses: ["battery"],
  theme: (ctx) => ({ bg: "#0C1A24", fg: "#F0F9FF", accent: ctx.params.color, muted: "#1E3A4C" }),
  initialState: { n: 0 },
  actions: {
    add(ctx) { ctx.state.n += 1; },
  },
  render(ctx) {
    return Column({ gap: 6 }, Modifier.padding(14),
      Text(ctx.params.title, { style: "caption", color: "accent" }),
      Spacer(),
      Text(String(ctx.state.n), { style: "display" }),
      Button("+", action("add"), {}, Modifier.fillMaxWidth()));
  },
});
```

The API is in [SPEC.md](SPEC.md) and the tree it lowers to in [TREE.md](TREE.md). There are
45 sample widgets in [samples/](samples/): clocks and calendars in English, Malayalam, Hindi
and Tamil, countdowns, weather, battery and phone status, charts, a world clock, a next-alarm
widget, a Bitcoin price that fetches, a value from any JSON API, OpenRouter credits, Claude and
OpenAI API spend, and turn-based games (snake, tic-tac-toe, 2048).

## What is in this repo

| Path | What it is |
| --- | --- |
| `js` | The runtime (`dotwidget.js`), the JSON-to-JavaScript converter (`legacy.js`), and Node tools: `check.mjs` (check widgets), `from-json.mjs` (convert old JSON widgets), `build.mjs` (copy the runtime into Kotlin and Swift). |
| `kotlin/dotwidget-core` | Kotlin Multiplatform (JVM, Android, iOS): the widget runtime API (`WidgetRuntime`, `WidgetSession`, `SystemInfo`), the tree model, validator and binding resolver. |
| `kotlin/dotwidget-quickjs` | The QuickJS engine for `dotwidget-core` (JVM and Android), with memory, stack and time limits and cached bytecode. |
| `kotlin/dotwidget-compose` | Compose Multiplatform renderer; `JsWidgetPreview` runs a widget live in an app. |
| `android/dotwidget-glance` | Android home screens: `JsAppWidget`, `JsWidgets` (tree cache, refresh, timeline alarms, button actions) and `AndroidSystemInfo`. |
| `ios/DotWidgetKit` | Swift package `DotWidgetKit`: `JSWidgetSession` on JavaScriptCore, `IOSSystemInfo`, `JSWidgetView` for apps, `JSHomeWidget` for WidgetKit timelines and buttons, plus the tree model, validator and `DotWidgetView`. The manifest is `Package.swift` at the repo root. |
| `rust` | Rust crate `dotwidget-engine`: tree validator, and `dotwidget_engine::js` (QuickJS, on by default) to check widgets and convert old JSON on servers. |
| `conformance` | Shared test corpus: invalid trees with the error each must raise, expected binding output, and the old JSON samples the converter is tested on. |
| `android/demo`, `ios/Demo` | Demo apps: a live gallery of the samples and home-screen widgets that show them. |

## Quick start

### Android

Until the libraries are on Maven Central, add this repo as a Git submodule and include it as a
composite build (`includeBuild("dotwidget")`), then depend on
`io.github.ajeshab.dotwidget:dotwidget-glance`.

```kotlin
class MyWidget : JsAppWidget()
class MyWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = MyWidget() }

class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        JsWidgets.install(this, MyStore(), listOf(MyWidget()))
    }
}

// Your app decides which widget each placed app widget shows and keeps its state.
class MyStore : JsWidgetStore {
    override suspend fun widgetFor(context: Context, appWidgetId: Int) =
        JsWidgetRecord(key = "tally-1", source = context.assets.open("tally.js").reader().readText())
    override suspend fun saveState(context: Context, appWidgetId: Int, key: String, state: JsonElement) { /* save */ }
}
```

Buttons run through `JsActionCallback`, refreshes through `JsWidgets.renderAll(context, load =
true)` (call it from WorkManager), and `timeline()` moments through `JsTimelineReceiver`.
Declare the receivers as in `android/demo`.

### iOS

Add the package `https://github.com/AjeshAB/dotwidget` and depend on `DotWidgetKit`.

```swift
// Timeline provider: run JavaScript here, never in the view.
let entries = JSHomeWidget.entries(source: source, size: WidgetSize(context.family),
                                   state: store.state(for: id), system: IOSSystemInfo.current())

// View: buttons become App Intent buttons (iOS 17).
DotWidgetView(spec: entry.spec, device: DeviceSnapshot(now: entry.date), actionButton: { tap, label in
    AnyView(Button(intent: RunWidgetAction(widget: id, name: tap.name ?? "", args: tap.args)) { label })
})
```

`RunWidgetAction` is your App Intent; it calls `JSHomeWidget.run(...)`. See `ios/Demo` for a
complete widget extension. In apps, `JSWidgetView(model: JSWidgetModel(source:size:))` runs a
widget live, with buttons and game ticks.

### Server (Rust)

```rust
let report = dotwidget_engine::js::check(&source);
if !report.problems.is_empty() {
    // report.problems and report.warnings say what to fix; report.info is what inspect() said
}
let (js, notes) = dotwidget_engine::js::to_js(&old_json, "My widget")?;
```

### Checking widgets

```sh
node js/check.mjs samples/*.js           # every size, light and dark, taps, ticks, load, timeline
node js/from-json.mjs old.json > new.js   # convert an old JSON widget
```

## Building and testing

```sh
node js/build.mjs                      # after changing js/dotwidget.js or js/legacy.js
node js/check.mjs samples/*.js         # every sample, every size
./gradlew :dotwidget-core:jvmTest        # tree validator, resolver and conformance
./gradlew :dotwidget-quickjs:jvmTest     # the samples in QuickJS, the converter, limits, fetch rules
./gradlew :dotwidget-compose:desktopTest # renders every sample to PNG under build/goldens
(cd rust && cargo test)                # Rust validator and checker on the same corpus
swift test                             # JavaScriptCore runtime, samples and conformance (macOS)
```

The Android modules (`dotwidget-glance`, `demo-android`) are included only when an Android SDK
is found (`ANDROID_HOME` or `local.properties`). Then:

```sh
./gradlew :demo-android:installDebug
```

For the iOS demo, install [XcodeGen](https://github.com/yonaskolb/XcodeGen) and run
`cd ios/Demo && xcodegen && open DotWidgetDemo.xcodeproj`.

CI runs all of these on every push (`.github/workflows/ci.yml`).

## Versioning

The runtime, the tree format and the libraries are versioned separately. The runtime is
version 4 (`__dotwidget.version`) and emits version 3 trees. Tree parsers are strict, so each tree
version is frozen once released; see [TREE.md](TREE.md#versioning). The libraries follow semantic
versioning from 0.1.0; before 1.0 their APIs may still change.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Changes to the runtime go in `js/` and are copied into
Kotlin and Swift with `node js/build.mjs`; changes to the tree need a conformance case and
matching changes in every validator.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
