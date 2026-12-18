# Changelog

## 0.1.0 (unreleased)

First public version.

- DotSpec v1 format, documented in SPEC.md, with a generated JSON Schema.
- Kotlin Multiplatform core: strict parser, validator, auto-fix and binding resolver.
- Android Glance renderer with a ready-made `DotSpecAppWidget`.
- Compose Multiplatform preview renderer.
- Swift package `DotSpecKit`: validator, auto-fix (on the JSON), resolver, SwiftUI `DotSpecView` and WidgetKit helpers.
- Rust crate `dotspec`: parser, validator and auto-fix.
- Shared conformance corpus, 20 sample widgets and demo apps for Android and iOS.
- DotSpec v2, with its own generated schema, in every library:
  - Nodes `chart` (bar, line, area), `grid` (dots or squares from values or progress),
    `dotmatrix` (5x7 dot-matrix text), `clock` (live analog clock, optional zone) and `image`
    (a picture the host app supplies by key).
  - Progress `kind: "arc"` and `segments`.
  - Containers: `gradient`, `border` and `borderWidth`, `pill`, `width` and `height`, and
    `padTop`, `padBottom`, `padStart`, `padEnd`. Theme `pill`.
  - Text `weight`, `size` and `strike`.
  - 16 more icons, and up to 40 nodes.
  - Validators report `version` when a v1 spec uses a v2 feature, and auto-fix raises `v`.
  - Renderer hooks for pictures: `images` on `DotSpecPreview` and `DotSpecView`, and
    `DotSpecAppWidget.image(context, key)` on Android.
  - 11 new samples and 17 new conformance cases.
  - Node `game`: snake or a space shooter on a dot board, with shared rules in
    `Games.kt` and `Games.swift`. Apps play it in real time (`interactive`); home-screen
    widgets move one turn per button tap through `gameAction` (Glance) and `gameButton`
    (SwiftUI, for `Button(intent:)`).
  - Android widgets draw dot-matrix text with a clock binding as a live clock in the Doto
    font, so it ticks every minute instead of waiting for the next widget update.
