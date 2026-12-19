# DotSpec

This document defines versions 1, 2 and 3 of the DotSpec format. Everything up to
[Version 2](#version-2) is v1, which is frozen; v2 keeps all of it and adds the fields, nodes
and icons listed in that section, and [Version 3](#version-3) adds game rules, tap actions and
html pages on top of v2. The Kotlin types in `kotlin/dotspec-core` are the reference; the JSON
Schemas [schema/dotspec.v1.schema.json](schema/dotspec.v1.schema.json),
[schema/dotspec.v2.schema.json](schema/dotspec.v2.schema.json) and
[schema/dotspec.v3.schema.json](schema/dotspec.v3.schema.json) are generated from them, and the
validators in Kotlin, Swift and Rust all pass the corpus in [conformance/](conformance/).

## Principles

- **Data, not code.** A spec has no scripts, URLs or expressions. Text can only insert values
  from a fixed list of bindings.
- **Strict.** Unknown keys, unknown node types, unknown bindings and unknown icon names are
  errors. A spec that fails validation must not be rendered.
- **Small.** Limits keep every spec drawable within the constraints of Android RemoteViews and
  WidgetKit, and cheap to refresh.

## Document

| Key | Type | Default | Notes |
| --- | --- | --- | --- |
| `v` | integer | 1 | Format version: 1 or 2. Use the lowest version whose features the spec uses. |
| `size` | `small`, `medium`, `large` | required | Home-screen grid size: 2x2, 4x2, 4x4. |
| `theme` | Theme | see below | Colours, font and corner radius. |
| `data` | object of data sources | `{}` | At most 4. Keys match `^[a-z][a-z0-9_]{0,15}$` and may not reuse a global namespace. |
| `root` | Node | required | The layout tree. |

### Theme

| Key | Default | Notes |
| --- | --- | --- |
| `bg` | `#101014` | Widget background. |
| `fg` | `#F5F5F0` | Default text and icon colour. |
| `accent` | `#FF4D2E` | Default progress and shape colour. |
| `muted` | `#8A8A90` | Default progress track colour. |
| `font` | `sans` | `sans`, `serif`, `mono`, `condensed`, `noto_sans_malayalam`, `noto_sans_devanagari`, `noto_sans_tamil`. |
| `radius` | 24 | Widget corner radius, 0 to 32. Platforms may clip to their own shape. |

Colours are `#RRGGBB` or `#RRGGBBAA`. Wherever a node takes a colour it also accepts the theme
tokens `bg`, `fg`, `accent` and `muted`. The validator warns (does not fail) when `fg` on `bg`
has a contrast ratio under 3:1.

## Nodes

Every node has `type` and two optional booleans:

- `grow`: take the remaining space along the parent's main axis.
- `fill`: stretch across the parent's cross axis (for example full width inside a column).

Containers (`column`, `row`, `stack`) take `children` (at most 10), `padding` (0 to 32), `bg`
(colour) and `radius` (0 to 32).

| Type | Fields (default) |
| --- | --- |
| `column` | `gap` (0, max 24), `align` cross axis (`start`), `arrange` main axis (`start`). Align values: `start`, `center`, `end`. |
| `row` | `gap` (0, max 24), `align` cross axis (`center`), `arrange` main axis (`start`). |
| `stack` | Children drawn on top of each other, first at the back. `align` (`center`): `top_start`, `top`, `top_end`, `start`, `center`, `end`, `bottom_start`, `bottom`, `bottom_end`. |
| `spacer` | `size` (0 to 48). Without `size` it grows to fill the remaining space. |
| `text` | `value` (required, up to 120 characters, may contain bindings), `style` (`body`), `color` (`fg`), `align` (`start`), `maxLines` (2, range 1 to 4), `font` (theme font). |
| `icon` | `name` (required): a bundled icon or `{{weather.icon}}`. `size` (24, range 12 to 64), `color` (`fg`). |
| `progress` | `value` (required): a number from 0 to 1 or a numeric binding. `kind` `bar` or `ring` (`bar`), `color` (`accent`), `track` (`muted`), `size` ring diameter (48, range 16 to 160), `thickness` (6, range 2 to 16). |
| `shape` | `shape` `dot`, `line` or `rect` (`dot`), `size` dot diameter or line thickness (8, range 1 to 64), `width` and `height` for rects (1 to 320), `color` (`accent`), `radius` (0). |

Text styles, in sp on Android and points on iOS:

| Style | Size | Weight |
| --- | --- | --- |
| `display` | 44 | 300 |
| `headline` | 28 | 500 |
| `title` | 20 | 600 |
| `body` | 15 | 400 |
| `caption` | 12 | 500 |
| `label` | 11 | 700 |

Bundled icons: `sun`, `moon`, `cloud`, `rain`, `snow`, `bolt`, `drop`, `battery`, `heart`,
`star`, `sparkle`, `check`, `clock`, `calendar`, `pin`, `music`.

### Tree limits

- Depth at most 6 (the root is depth 1).
- At most 30 nodes in total (40 in v2).
- Text may not contain control characters or anything that looks like a URL or domain name.

## Bindings

Text values insert live values with `{{namespace.field}}`. Spaces inside the braces are
allowed. A binding's *kind* says where it may be used: `text` bindings in text, `number`
bindings (a fraction from 0 to 1) in `progress.value` and also in text, `icon` bindings in
`icon.name`. *Changes* tells renderers how often to refresh: `clock` values are drawn by system
clock views and tick on their own, `minute` and `daily` values need timeline entries, and
`battery` and `network` values come from data the host app supplies.

### Global bindings

These always exist.

#### time

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{time.hm}}` | text | clock | 14:05 |
| `{{time.hm12}}` | text | clock | 2:05 |
| `{{time.ampm}}` | text | clock | PM |
| `{{time.hour}}` | text | clock | 14 |
| `{{time.hour12}}` | text | clock | 2 |
| `{{time.minute}}` | text | clock | 05 |

#### date

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{date.day}}` | text | daily | 18 |
| `{{date.day2}}` | text | daily | 08 |
| `{{date.weekday}}` | text | daily | Friday |
| `{{date.weekday_short}}` | text | daily | Fri |
| `{{date.month}}` | text | daily | December |
| `{{date.month_short}}` | text | daily | Dec |
| `{{date.month_num}}` | text | daily | 12 |
| `{{date.year}}` | text | daily | 2026 |
| `{{date.weekday_ml}}` | text | daily | വെള്ളി |
| `{{date.month_ml}}` | text | daily | ഡിസംബർ |
| `{{date.weekday_hi}}` | text | daily | शुक्रवार |
| `{{date.month_hi}}` | text | daily | दिसंबर |
| `{{date.weekday_ta}}` | text | daily | வெள்ளி |
| `{{date.month_ta}}` | text | daily | டிசம்பர் |
| `{{date.day_of_year}}` | text | daily | 352 |
| `{{date.year_progress}}` | number | daily | 0.96 |
| `{{date.year_progress_pct}}` | text | daily | 96 |
| `{{date.month_progress}}` | number | daily | 0.58 |
| `{{date.day_progress}}` | number | minute | 0.59 |
| `{{date.day_progress_pct}}` | text | minute | 59 |

#### battery

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{battery.level}}` | text | battery | 82 |
| `{{battery.fraction}}` | number | battery | 0.82 |
| `{{battery.state}}` | text | battery | Charging |

#### weather

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{weather.temp}}` | text | network | 29 |
| `{{weather.high}}` | text | network | 31 |
| `{{weather.low}}` | text | network | 24 |
| `{{weather.condition}}` | text | network | Light rain |
| `{{weather.place}}` | text | network | Kochi |
| `{{weather.icon}}` | icon | network | rain |

#### quote

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{quote.text}}` | text | network | Well begun is half done. |
| `{{quote.author}}` | text | network | Aristotle |

Battery, weather and quote come from the host app. When a value is missing, numbers show
`--`, words show an empty string, a fraction is 0 and `{{weather.icon}}` shows `cloud`, so a
spec never shows a raw binding.

### Data sources

Each entry in `data` adds a namespace named by its key.

#### countdown

```json
"ny": { "source": "countdown", "to": "2027-01-01", "from": "2026-12-01", "label": "New Year" }
```

`to` is required (`YYYY-MM-DD`). `from` is optional and needed for `progress`; it must be before
`to`. `label` is up to 40 characters.

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{key.days}}` | text | daily | 251 |
| `{{key.weeks}}` | text | daily | 35 |
| `{{key.label}}` | text | static | Onam |
| `{{key.date}}` | text | static | 26 Aug |
| `{{key.progress}}` | number | daily | 0.31 |
| `{{key.progress_pct}}` | text | daily | 31 |

Days count down to 0 and stay at 0 after the date.

#### clock

```json
"dxb": { "source": "clock", "tz": "Asia/Dubai", "label": "Dubai" }
```

`tz` is an IANA time zone id. `label` is up to 24 characters; without it, `{{key.label}}` is the
last part of the zone id (`Dubai`).

| Binding | Kind | Changes | Example |
| --- | --- | --- | --- |
| `{{key.hm}}` | text | clock | 18:35 |
| `{{key.hm12}}` | text | clock | 6:35 |
| `{{key.ampm}}` | text | clock | PM |
| `{{key.weekday_short}}` | text | daily | Fri |
| `{{key.label}}` | text | static | Dubai |

## Errors

The validator returns issues with a JSON path, a code and a readable message. Error codes:
`parse`, `version`, `empty`, `depth`, `node_count`, `children`, `data_count`, `data_key`,
`date`, `date_order`, `timezone`, `binding`, `icon`, `color`, `range`, `value`, `length`,
`control_chars`, `url`, and in v2 `values`, `cells`, `grid`, `gradient`, `glyph`, `zone` and
`image_src`, `games`, and in v3 `game`, `thing`, `rules`, `tap`, `html` and `edit`. The one warning code is `contrast`. Implementations must report the
same code for each case in `conformance/invalid.json`; messages may differ.

## Version 2

Set `"v": 2` to use anything in this section. A v1 spec that uses a v2 feature fails with code
`version` at that feature's path, and auto-fix raises `v` to the lowest version the spec needs.
A spec whose `v` is not 1, 2 or 3 fails with `version`.

### Styling

| Where | Key | Notes |
| --- | --- | --- |
| Theme | `pill` | `false`. Fully rounded widget, so a small widget becomes a circle. iOS keeps the system widget shape. |
| Containers | `padTop`, `padBottom`, `padStart`, `padEnd` | 0 to 32. Override `padding` on one side. |
| Containers | `gradient` | `{"colors": [2 or 3 colours], "angle": 180}`. Drawn instead of `bg`. `angle` 0 to 359 with CSS meaning: 0 runs bottom to top, 90 left to right, 180 top to bottom. |
| Containers | `border`, `borderWidth` | Border colour, and width 1 to 4 (1). Drawn inside the box. |
| Containers | `pill` | `false`. Fully rounded ends; a square box becomes a circle. Overrides `radius`. |
| Containers | `width`, `height` | 1 to 360. Fixed outer size, padding included. |
| `text` | `weight` | `thin`, `light`, `regular`, `medium`, `semibold`, `bold`, `black`. Overrides the style's weight. |
| `text` | `size` | 8 to 120. Overrides the style's size. |
| `text` | `strike` | `false`. Strike-through, for example a done checklist item. |
| `progress` | `kind: "arc"` | An open ring, a gauge, that starts at 135 degrees and sweeps 270, leaving the gap at the bottom. |
| `progress` | `segments` | 0 to 60 (0). Above 1 splits a bar, ring or arc into that many pieces. |

New icons: `play`, `pause`, `plus`, `arrow_up`, `arrow_down`, `arrow_right`, `circle`,
`check_circle`, `flame`, `mail`, `wifi`, `bell`, `home`, `lock`, `person`, `bed`.

### New nodes

| Type | Fields (default) |
| --- | --- |
| `chart` | `values` (required, 2 to 32 numbers from 0 to 1000000), `kind` `bar`, `line` or `area` (`bar`), `max` (largest value), `color` (`accent`), `dim` (`muted`), `track` (none), `highlight` index (none), `height` (64, range 16 to 240), `width` (fills the width, range 16 to 360), `gap` (3, max 12), `radius` bar corners (2, max 16), `thickness` line width (2, range 1 to 8). |
| `grid` | `rows` (1 to 16) and `cols` (1 to 32), required, at most 400 cells. Exactly one of `values` (a level from 0 to 1 per cell, row by row; missing cells are 0) or `progress` (a number or numeric binding; fills that fraction of cells from the first). `cell` (6, range 2 to 32), `gap` (3, max 12), `shape` `dot` or `square` (`dot`), `color` (`accent`), `track` (`muted`). |
| `dotmatrix` | `value` (required, up to 48 characters, bindings allowed) drawn as a 5x7 dot-matrix display. `dot` diameter (3, range 1 to 12), `gap` (1, max 6), `shape` (`dot`), `color` (`fg`), `off` colour of unlit dots (none). Characters: digits, A to Z (lowercase draws as uppercase), space and `: . , ' ! - + / % ? #` and the degree sign. Any other literal character fails with `glyph`. |
| `clock` | A live analog clock. `size` (96, range 32 to 240), `face` colour (none), `hands` hour hand (`fg`), `accent` minute hand and centre dot (`accent`), `ticks` `none`, `hours` or `minutes` (`hours`), `tickColor` (`muted`), `zone` the key of a `clock` data source for another time zone (device zone). A zone that names no clock source fails with `zone`. |
| `game` | A small game on a dot board. `kind` `snake` or `shooter` (required), `cols` (12, range 6 to 24), `rows` (8, range 5 to 16), `cell` (6, range 2 to 32), `gap` (2, max 12), `shape` (`dot`), `color` the snake or the ship and its shots (`accent`), `target` food or enemies (`fg`), `track` empty cells (`muted`), `speed` in apps (5, range 1 to 10), `controls` the score and buttons under the board (`true`). At most one per spec, or it fails with `games`. See Games below. |
| `image` | `src` (required) is a key the host app maps to a picture, never a URL; anything else fails with `image_src`. `width` and `height` (1 to 360; 48 each when neither is set and the node doesn't grow or fill), `fit` `cover` or `contain` (`cover`), `radius` (0), `pill` (`false`), `scrim` colour laid over the picture (none), `blur` (0, max 24). Until the host supplies the picture, renderers draw a box in `muted` at 35% opacity. |

### Drawing rules

All renderers share these rules (the code is in `Geometry.kt`, `Geometry` in `V2.swift`), so a
v2 spec looks the same everywhere.

- **Segments.** The gap between segments is `min(0.02, 0.3 / segments)` of the whole length.
  A value lights `round(fraction * segments)` segments.
- **Charts.** The scale runs from 0 to `max`, or to the largest value. Bars share the width
  equally after the gaps. With `highlight`, that bar or point uses `color` and the other bars
  `dim`; without it every bar uses `color`. `track` fills each bar's full-height slot. Lines
  are inset by half their thickness; `area` fills below the line with `color` at 25% opacity,
  and a highlighted point is a dot twice the line thickness in radius.
- **Grids.** A cell at level 0 is drawn in `track`; any other level uses `color` at opacity
  `0.3 + 0.7 * level`. Squares have corners of a quarter of the cell.
- **Clocks.** With `s` the size: ticks start `0.06 s` in from the edge; hour ticks are
  `0.08 s` long and `0.025 s` wide, minute ticks `0.04 s` and `0.012 s`. The hour hand is half
  the radius long and `0.05 s` wide; the minute hand three quarters of the radius and `0.035 s`
  wide; the centre dot has radius `0.04 s`.
- **Images.** Blur is a soft approximation, not an exact radius. Pictures never come from the
  spec itself.

### Games

A `game` node is played, not only drawn. The rules live in `Games.kt` and `Games.swift`
(same rules, same random numbers, same state JSON), and hosts keep a game's state between
moves.

- **Snake.** Starts as three cells in the middle row heading right, with one piece of food.
  It moves one cell per tick, wraps around the edges, cannot turn straight back, grows by one
  and scores a point when it eats, and ends when it runs into itself or fills the board.
- **Shooter.** The ship sits on the bottom row and moves left and right; fire launches a shot
  that rises one row per tick. Enemies appear on the top row every third tick and fall one row
  every second tick. Each one hit scores a point; each one that reaches the bottom costs a life
  out of three. The status line shows the score and a `+` per life left.
- **Buttons.** Snake shows left, up, down and right; the shooter shows left, fire and right.
  Any move after a game ends starts a new one and keeps the best score.
- **In apps** (`DotSpecPreview(interactive = true)`, `DotSpecView(interactive: true)`) the
  game runs in real time at `560 - 45 * speed` ms per tick: tap the board to start, swipe or
  use the buttons.
- **On home screens** a widget cannot run in real time. Each button tap is one turn
  (`Games.step`: the move, then one tick), so the game waits for you between taps. Android
  hosts pass a `gameAction`; iOS 17 hosts pass a `gameButton` that wraps each button in
  `Button(intent:)`. Without these the buttons do nothing.

Platform notes: Android widgets (Glance) draw charts, grids, dot-matrix text, gradients and
images as bitmaps at refresh time. Dot-matrix text with a clock binding is drawn instead as a
live clock in Doto, a dot-matrix font, so it ticks every minute but shows no unlit dots and its
glyphs differ slightly from the 5x7 font above. Analog clocks tick by themselves on Android 12
and later. Glance has three
text weights (normal, medium, bold). Corner clipping needs Android 12, except for gradients and
images, whose corners are drawn into the bitmap.

## Version 3

Set `"v": 3` to use anything in this section. A v1 or v2 spec that uses a v3 feature fails
with code `version` at that feature's path, and auto-fix raises `v`. v1 and v2 specs keep
working unchanged.

v3 adds three things: games described as data (`rules` on a `game` node), tap actions, and an
`html` node that runs a small offline web page inside the host app. Schema:
`schema/dotspec.v3.schema.json`.

### Game rules

A `game` node takes either `kind` (the built-in snake or shooter) or `rules`, never both
(code `game`). Rules describe a whole game:

```json
{ "type": "game", "cols": 16, "rows": 10, "speed": 5,
  "rules": {
    "things": [
      { "id": "head", "color": "accent" },
      { "id": "body", "color": "accent", "opacity": 0.6 },
      { "id": "food", "color": "fg" }
    ],
    "player": { "thing": "head", "tail": { "thing": "body", "length": 2 }, "edge": "wrap" },
    "spawn": [ { "thing": "food", "keep": 1 } ],
    "hits": [
      { "a": "head", "b": "food", "do": ["remove_b", "score", "grow"] },
      { "a": "head", "b": "body", "do": ["lose"] }
    ],
    "when": [ { "value": "score", "at": 10, "speed": 7 } ]
  } }
```

| Key | Fields (default) |
| --- | --- |
| `things` | 1 to 8. `id` (required; lowercase letters, digits and `_`, not `top`, `bottom`, `left` or `right`), `color` (`accent`), `shape` `dot` or `square` (the node's), `opacity` 0.1 to 1 (1), `move` `{"dx": -1..1, "dy": -1..1, "every": 1..10}` (none), `edge` what a moving thing does at the board's edge: `remove`, `wrap`, `bounce` or `stop` (`remove`). |
| `player` | `thing` (required), `x` and `y` start cell (the middle; negative counts from the right or bottom), `control` `steer` (keeps moving, buttons turn it) or `step` (moves only when a button is pressed) (`steer`), `dir` `up`, `down`, `left`, `right` (`right`), `every` ticks per move (1, max 10), `axis` `both`, `x` or `y` (`both`), `edge` `wrap`, `stop` or `lose` (`stop`), `reverse` may turn straight back (`false`), `tail` `{"thing", "length": 0..32}` (a snake's body), `body` `{"thing", "cells": [[dx, dy], ...]}` (up to 8 fixed cells around the head, offsets -2 to 2), `fire` `{"thing", "max": 1..8}` (fires that thing from the head; it needs a `move`), `fall` ticks per one-row fall, 0 for none (0, max 10), `jump` rows an up press moves with `step` control (1, max 4). |
| `spawn` | Up to 8. `thing` (required), `at` `random`, `top`, `bottom`, `left`, `right`, `cells` or `area` (`random`), `start` how many at the start (0; for `cells` and `area`, all of them), `every` ticks between new ones, 0 for none (0, max 100), `keep` tops up to this many (0, max 16), `max` on the board at once (120), `cells` `[[x, y], ...]` for `at: cells` (up to 64), `area` `{"x", "y", "w", "h"}` for `at: area`. |
| `hits` | Up to 16. `a` a thing, `b` a thing or an edge (`top`, `bottom`, `left`, `right`), `do` 1 to 6 actions, `points` for `score` (1, max 100). Actions: `remove_a`, `remove_b`, `score`, `grow` (the tail, by one), `life` (lose one), `lose`, `win`, `bounce_a`, `bounce_b`, `reset` (the player back to its start). The player's own parts can't be removed or bounced. |
| `when` | Value rules, up to 8. Each fires once per game when `value` (`score`, `tick`, `lives` or `length`) reaches `at` (0 to 9999; for `lives`, drops to it). It can `do` actions (no `_a` or `_b` ones), set `speed` (1 to 10), or change a spawn's rate with `spawn` (its index) and `every` together. "When the score reaches 10, go faster" is `{"value": "score", "at": 10, "speed": 7}`. |
| ending | `lives` (1, max 9), `goal` score that wins, 0 for none (0, max 999), `clear` a thing whose last one leaves the board wins, `scoreEvery` a point every N ticks (0), `faster` +1 speed every N points (0). Filling the board with the player also wins. |

One tick, in order: the player moves (or falls), every thing with a `move` moves and meets the
edges, spawns place new things, hits apply in the order listed, spawns with `keep` top up,
`scoreEvery` adds its point, value rules fire, then the game checks for a win. A button press
turns the player (`steer`), moves it at once (`step`) or fires, then hits, value rules and the
win check run. Two things that swap cells in one tick count as meeting. The engines are
`GameEngine.kt`, `GameEngine.swift` and the Rust crate's checks; `conformance/games.json`
replays the same moves on each and compares the board, score and random-number state.

Buttons come from the rules: arrows for the player's `axis`, plus fire in the middle when the
player has `fire`. Errors use codes `thing` (unknown or bad ids), `rules` (rules that can't
work, like `grow` without a tail), `range` and `color`.

### Tap actions

`tap` on the widget, or on a `column`, `row` or `stack`, says what a tap does. A tapped
container wins over the widget's own action.

| `do` | Fields | What happens |
| --- | --- | --- |
| `open` (default) | none | Opens the widget in the host app. |
| `sheet` | `title` (up to 40), `text` (up to 120), `rows` up to 6 `{"label", "value"}` (up to 40 each). Bindings allowed. At least one of them. | The host app shows a small sheet with these details. |
| `app` | `android` a package id like `com.spotify.music`, `ios` a URL scheme like `spotify`, or both; optional `title`. | Opens that app. Never a web address: schemes like `http`, `file`, `tel`, `sms` and `mailto` fail. |
| `none` | none | Taps do nothing. |

Errors use code `tap`. Small iPhone widgets have one tap target, so only the widget's own
action works there. An `app` action with no target for a platform does nothing on it.

```json
"tap": { "do": "sheet", "title": "Trip to {{trip.label}}", "rows": [ { "label": "Days", "value": "{{trip.days}}" } ] }
```

### HTML pages

An `html` node is a small page: `html` (required, up to 16000 characters), `css` (up to 8000),
`js` (up to 16000), `height` (1 to 360; 120 when it neither grows nor fills), `label` (up to
40, shown when no picture is available), `grow`, `fill`. At most one per spec.

- It runs only inside the host app, in a web view with JavaScript on and everything else off:
  no network, no storage, no files, no other pages. `HtmlPage.document` builds the page with a
  strict Content Security Policy and the theme as CSS variables (`--bg`, `--fg`, `--accent`,
  `--muted`).
- The page talks to the app only through `dotspec.tap(action)`, which asks for a tap action
  from the table above. Hosts pass what they receive to `HtmlPage.readTap`, which checks it by
  the same rules as a spec's taps.
- Home-screen widgets can't run web pages on Android or iOS. They show the picture the host app
  saved under the image key `html` (a snapshot of the page), or the `label`.
- The validator rejects pages that could reach out (code `html`): tags like `<script>`,
  `<iframe>`, `<form>`, `<link>` and `<meta>` (scripts go in `js`), links (`http:`, `//`),
  network and storage APIs, other windows and `eval`.

### Edits

`DotSpecEdits` (Kotlin, Swift) and `dotspec::edit` (Rust) change a spec with small, checked
operations, so a builder or a model can change one value without resending the whole spec.
Paths are the validator's paths. The result is parsed and validated; errors in the edit itself
use code `edit`. At most 64 operations at once.

```json
{ "ops": [
  { "op": "set", "path": "$.root.children[1].rules.lives", "value": 3 },
  { "op": "add", "path": "$.root.children[1].rules.when", "value": { "value": "score", "at": 10, "speed": 7 } },
  { "op": "remove", "path": "$.tap" }
] }
```

`set` replaces or adds a value. `add` appends to a list, or inserts before an index
(`...hits[0]`). `remove` deletes a key or a list item.

### Platform support

`Support.of(spec)` (Kotlin, Swift) and `dotspec::Support::of` (Rust) report, per platform,
whether everything in a spec works there (`full`), how it runs in the app and on the home
screen (`live`, `turns` for games that move one step per tap, `snapshot` for html pages), and
short notes. Host apps use it for badges and filters.

| | In the app | On the home screen |
| --- | --- | --- |
| Rule games | Real time | One step per tap (iOS 17 or later; Android) |
| Tap actions | All | All; small iPhone widgets use the widget's own action only |
| HTML pages | Live, offline web view | Snapshot picture or label |

## Versioning

- `v` is the format version. This document covers v1, v2 and v3.
- Parsers are strict, so a field an older parser doesn't know makes the spec invalid there.
  For that reason v1 is frozen, and v2 is frozen once released: new fields, node types,
  bindings, icons or fonts go into a new version.
- A renderer must reject a spec whose `v` it doesn't support, and libraries keep supporting
  every earlier version.
- Fixes that only make validators agree with this document, or with each other, are not format
  changes. They come with a conformance case.
- The schema for each version is published at
  `schema/dotspec.v<N>.schema.json` and never edited after release except for documentation.
