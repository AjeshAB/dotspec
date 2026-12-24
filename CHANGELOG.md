# Changelog

## 0.2.0 (unreleased)

Widgets are JavaScript now. This replaces the JSON widget format.

- DotSpec is now DotWidget. The repository is github.com/AjeshAB/dotwidget, and every name
  follows:
  - Kotlin: package `io.github.ajeshab.dotwidget`, modules `dotwidget-core`,
    `dotwidget-quickjs`, `dotwidget-compose`, `dotwidget-glance` (Gradle build
    `dotwidget-engine`). Android resources start with `dotwidget_`.
  - Swift: package `DotWidget`, library `DotWidgetKit`.
  - Rust: crate `dotwidget-engine` (`dotwidget_engine::` in code), because apps that use the
    engine are often called dotwidget themselves.
  - Types: the widget tree `DotSpec` is `DotWidgetSpec`, so it doesn't clash with an app or
    Swift module named DotWidget. `DotSpecJson`, `DotSpecValidator`, `DotSpecView`,
    `DotSpecPreview`, `DotSpecAppWidget`, `DotSpecGlanceRenderer` and `DotSpecTimeline` start
    with `DotWidget`; `DotSpecWidgetView` is `DotWidgetHomeView`.
  - The runtime is `js/dotwidget.js` and its entry points are on `globalThis.__dotwidget`.
    `__dotspec` stays as another name for the same object, for widget code that reads it.
  - Data already on phones keeps working: Android moves the old `dotspec` files and preferences
    on `JsWidgets.install`, and reads old button and alarm keys; iOS reads the old `dotspec.`
    state keys. Widget scripts and JSON are unchanged.

- Home-screen buttons on Android show their result straight away. Glance keeps a widget's
  session alive for a while after it draws and doesn't call `provideGlance` again while it does,
  so a press in that window ran the action but drew the old board. `JsWidgets` now bumps a
  revision in the widget's Glance state after every new drawing, and `JsAppWidget` reads the
  cached trees again when it changes. `JsAppWidget.stateDefinition` is now fixed to Glance's
  preferences state.
- Game boards shrink to fit on the home screen too (Glance and SwiftUI), as the Compose preview
  already did: a grid whose siblings don't take the remaining space gets what they leave and
  scales down into it, so the buttons under a board stay on the widget.
- The Glance library's consumer rules keep `ActionCallback` constructors and `GlanceAppWidget`
  class names through R8, so minified apps can run home-screen actions and find placed widgets
  after an update.

- Runtime version 5: widgets can show data from any JSON API.
  - `api: { url, method, query, headers, body, pick }` makes a request on every refresh, with
    `{name}` filled from params and built-in times (`now`, `today`, `monthStart`, `monthStartUnix`
    and more). The picked response is kept, so a failed refresh still shows the last data, and
    reaches `render` as `ctx.api` (`ok`, `loading`, `stale`, `status`, `at`, `error`, `data`,
    `get`).
  - `pick(json, path, fallback)` with `[*]`, negative indexes and `| sum`, `| count`, `| max` and
    other combines.
  - `Param.secret` for the person's own API key: always an empty default, kept on the phone by
    hosts, never drawn. `Param.url` for an address the person types in; `fetch` may reach its
    host (https, a domain name, no IPs or local names).
  - `fetch` can `POST` with a body (16 KB) and sends the `Authorization` header, which was
    dropped before. Kotlin `WidgetHost.fetch(FetchRequest)` and Swift
    `WidgetHost.fetch(_: FetchRequest)` carry the method and body; hosts that only implement the
    GET `fetch` keep working.
  - `WidgetInfo` reports `hasApi`, `api`, `secretParams` and `allowedHosts(params)`.
  - Samples: any API value, OpenRouter credits, Claude API spend and OpenAI API spend.

- One runtime, `js/dotwidget.js`, for every platform: `widget({...})` with Compose-style UI
  (`Column`, `Row`, `Box`, `Text`, `ProgressRing`, `Chart`, `Board`, `TextClock`, `Button` and
  more, with `Modifier` chains), editor params (`Param.text`, `color`, `toggle`, `number`,
  `choice`, `date`, `zone`, `icon`), state and actions, `load` with `fetch` limited to declared
  hosts, and `timeline`.
- Phone data through `uses`: battery, storage, memory, network, power, device, and on Android
  ringer mode, next alarm and Do Not Disturb.
- Engines: QuickJS (`dotwidget-quickjs`, JVM and Android) with memory, stack and time
  limits and cached bytecode; JavaScriptCore on iOS (`JSWidgetSession`); QuickJS in Rust
  (`dotwidget_engine::js`) to check widgets on servers.
- Android: `JsAppWidget` and `JsWidgets` cache trees per size, run buttons through
  `ActionCallback` and redraw at `timeline` moments. iOS: `JSHomeWidget` builds timelines and
  runs App Intent buttons; `JSWidgetView` runs widgets live in apps. Compose:
  `JsWidgetPreview`.
- Trees: tap `action`, grid colour palettes, and v3 limits of 80 nodes and depth 8.
- Removed: JSON widgets as a format, the `game` node and its rules engine, the `html` node,
  auto-fix, spec edits and the JSON Schemas. `js/legacy.js` converts old JSON widgets to
  JavaScript; games and html pages become a note.
- 41 JavaScript samples, including snake, tic-tac-toe and 2048.
- Script errors are one line that names where they happened in the widget, like
  `SyntaxError: expecting ',' (widget.js line 67, column 7)`, on QuickJS and JavaScriptCore. With
  a bytecode cache, a syntax error found while compiling is now a `WidgetScriptException` too,
  so hosts that catch it (the AI maker's retry, editors, home-screen widgets) see it.
- The JSON converter no longer writes code that doesn't parse for an empty container, or
  crashes on a grid with only a progress value.

## 0.1.0 (unreleased)

First public version.

- DotWidget v1 format, documented in SPEC.md, with a generated JSON Schema.
- Kotlin Multiplatform core: strict parser, validator, auto-fix and binding resolver.
- Android Glance renderer with a ready-made `DotWidgetAppWidget`.
- Compose Multiplatform preview renderer.
- Swift package `DotWidgetKit`: validator, auto-fix (on the JSON), resolver, SwiftUI `DotWidgetView` and WidgetKit helpers.
- Rust crate `dotwidget-engine`: parser, validator and auto-fix.
- Shared conformance corpus, 20 sample widgets and demo apps for Android and iOS.
- DotWidget v2, with its own generated schema, in every library:
  - Nodes `chart` (bar, line, area), `grid` (dots or squares from values or progress),
    `dotmatrix` (5x7 dot-matrix text), `clock` (live analog clock, optional zone) and `image`
    (a picture the host app supplies by key).
  - Progress `kind: "arc"` and `segments`.
  - Containers: `gradient`, `border` and `borderWidth`, `pill`, `width` and `height`, and
    `padTop`, `padBottom`, `padStart`, `padEnd`. Theme `pill`.
  - Text `weight`, `size` and `strike`.
  - 16 more icons, and up to 40 nodes.
  - Validators report `version` when a v1 spec uses a v2 feature, and auto-fix raises `v`.
  - Renderer hooks for pictures: `images` on `DotWidgetPreview` and `DotWidgetView`, and
    `DotWidgetAppWidget.image(context, key)` on Android.
  - 11 new samples and 17 new conformance cases.
  - Node `game`: snake or a space shooter on a dot board, with shared rules in
    `Games.kt` and `Games.swift`. Apps play it in real time (`interactive`); home-screen
    widgets move one turn per button tap through `gameAction` (Glance) and `gameButton`
    (SwiftUI, for `Button(intent:)`).
  - Android widgets draw dot-matrix text with a clock binding as a live clock in the Doto
    font, so it ticks every minute instead of waiting for the next widget update.
- DotWidget v3, with its own generated schema (`schema/dotwidget.v3.schema.json`), in Kotlin,
  Swift and Rust. v1 and v2 specs keep working.
  - Game `rules`: up to 8 things, a player (steer or step, tail, fixed body, fire, falling and
    jumping), spawns, hits with actions, lives, goals, and value rules (`when`) that change
    speed, spawn rates or end the game when the score, tick, lives or length reach a value.
    One deterministic engine per platform (`GameEngine.kt`, `GameEngine.swift`), checked by
    replays in `conformance/games.json`.
  - `tap` actions on the widget and on containers: `open`, `sheet` (title, text, up to 6
    rows), `app` (Android package, iOS URL scheme) and `none`.
  - Node `html`: html, css and js run in an offline, sandboxed web view in the host app, with
    `dotwidget.tap` as the only bridge. Home screens show a snapshot or the label.
  - `DotWidgetEdits` / `dotwidget_engine::edit`: set, add and remove operations by path, validated.
  - `Support.of`: per-platform support report for badges and filters.
  - 6 new samples, 27 new conformance cases and 4 game replays.
