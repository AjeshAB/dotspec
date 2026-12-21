# DotSpec widgets

A DotSpec widget is one JavaScript file. It calls `widget({...})` once, with a `render(ctx)`
that returns UI built from Compose-style functions. The runtime lowers that UI to a small,
validated tree ([TREE.md](TREE.md)) that Glance, Compose and SwiftUI draw natively. Hosts run
JavaScript only to make trees (when the widget refreshes, a button is pressed or a game ticks),
never while a home screen draws.

```js
widget({
  name: "Countdown",
  sizes: ["small", "medium"],
  params: {
    title: Param.text("Onam", { label: "Event", max: 24 }),
    date: Param.date("2027-08-26", { label: "Date" }),
    accent: Param.color("#FBBF24", { label: "Accent" }),
  },
  theme: (ctx) => ({ bg: "#1C1917", fg: "#FFFFFF", accent: ctx.params.accent, muted: "#A8A29E" }),
  render(ctx) {
    const days = ctx.daysUntil(ctx.params.date);
    return Column({ gap: 4 }, Modifier.padding(16),
      Icon("sparkle", { size: 22, color: "accent" }),
      Spacer(),
      Text(String(days), { style: "display" }),
      Text("days to " + ctx.params.title, { style: "caption", color: "muted" }));
  },
});
```

The runtime is [js/dotspec.js](js/dotspec.js) (runtime version 4). The same file runs in
QuickJS on Android, the JVM and servers, and in JavaScriptCore on iPhone. `node js/check.mjs
<file.js>` checks a widget at every size, light and dark, several dates and font scales, and
runs its taps, ticks, load and timeline.

## widget()

| Key | Type | Default | Notes |
| --- | --- | --- | --- |
| `name` | string | `"Widget"` | Up to 40 characters. |
| `description` | string | none | Up to 120 characters. |
| `sizes` | list of `small`, `medium`, `large` | all three | Home-screen sizes the widget draws. |
| `params` | object of `Param.*` | `{}` | Settings people change in the editor. See Params. |
| `uses` | list of capabilities | `[]` | Phone data the widget reads. It sees only what it lists. See Phone data. |
| `hosts` | list of domain names | `[]` | The only hosts `fetch` may reach, https only. |
| `refresh` | minutes | 60 with `load`, else 0 | How often hosts run `load` (15 to 1440). |
| `tick` | milliseconds | 0 | For games: apps run the `tick` action this often (at least 100). Home screens can't tick, so a tick-based game moves one step per button press there. |
| `theme` | object or `(ctx) => object` | dark default | `bg`, `fg`, `accent`, `muted` (hex), `font`, `radius`, `pill`. |
| `initialState` | JSON | `{}` | State before any action. At most 64 KB as JSON. |
| `load(ctx)` | async function | none | Runs on refresh; may `fetch` and change `ctx.state`. |
| `render(ctx)` | function | required | Returns the UI. Must be quick and must not fetch. |
| `actions` | object of functions | `{}` | `name(ctx, args)` changes `ctx.state` (or returns `{ state }`); may be async. |
| `timeline(ctx)` | function | none | Moments (epoch ms, within two days, up to 48) when the widget should be drawn again, like midnight for a daily count. |

Mistakes don't stop a widget: a bad value is clamped or dropped, and the checker reports a
warning with its path. A script that throws, never returns, or uses too much memory fails
with an error instead.

## UI

Containers take any mix of a props object, a `Modifier` and children (UI, strings or numbers,
nested arrays; `null`, `false` and `true` are skipped).

| Function | Props |
| --- | --- |
| `Column(...)`, `Row(...)` | `gap`, `align` (`start`, `center`, `end`), `arrange` (`start`, `center`, `end`, `space_between`) |
| `Box(...)` | `align` (`top_start` … `bottom_end`, `center`). Children overlay. |
| `Card(...)` | A column with a background (`color`, default `muted`), `radius` 16 and `padding` 12. |
| `Spacer(size?)` | Fixed size, or shares the leftover space when no size is given. |
| `Text(value, props)` | `style` (`display`, `headline`, `title`, `body`, `caption`, `label`), `color`, `weight`, `size`, `maxLines` (1 to 4), `align`, `font`, `strike`. |
| `Icon(name, props)` | `size` (12 to 64), `color`. Names are in `__dotspec.icons`. |
| `Image(src, props)` | A picture the host supplies by key; `fit`, `radius`, `blur`, `scrim`. |
| `Progress(v, props)`, `ProgressBar`, `ProgressRing`, `ProgressArc` | `v` 0 to 1; `thickness`, `segments`, `track`, `color`, `size`. |
| `Chart(values, props)` | `kind` (`bar`, `line`, `area`), 2 to 32 values, `height`, `gap`, `radius`, `color`, `highlight`. |
| `Grid(props)` | Dot grids and heatmaps: `rows`, `cols`, `progress` or `values` (0 to 1), `cell`, `gap`, `shape`, `color`, `track`. |
| `Board(props)` | Game boards: `rows`, `cols` (up to 16 x 32, 400 cells), `cells` (whole numbers: 0 empty, n = `colors[n-1]`), `colors` (up to 8), `cell`, `gap`, `shape`, `track`. |
| `DotMatrix(text, props)` | Dot-matrix text; `format` instead of text makes a live clock. `dot`, `gap`, `color`, `off`. |
| `AnalogClock(props)` | Live analog clock; `zone`, `size`, `face`, `hands`, `ticks`, `tickColor`. |
| `TextClock(props)` | Live clock text: `format` like `"hm"` or `"{hm12} {ampm}"` (fields of `ctx.time`), `zone`, and the Text props. Home screens keep it ticking without running JavaScript. |
| `Divider(props)`, `Dot(props)`, `Rect(props)` | Lines and shapes: `color`, `thickness`, `length`, `size`, `width`, `height`, `radius`, `fill`. |
| `Button(label, onClick, props)` | A filled row: `color` (default `accent`), `textColor`, `icon`, `style`, `radius`, `padH`, `padV`. |
| `IconButton(icon, onClick, props)` | A round icon button. |

`Modifier` chains like Compose: `padding(n | {horizontal, vertical, start, top, end, bottom})`,
`size(w, h?)`, `width`, `height`, `fillMaxWidth()`, `fillMaxHeight()`, `fillMaxSize()`,
`weight(1)`, `background(color | Gradient([...], angle))`, `cornerRadius(r)` (or `clip`),
`pill()`, `border(width, color)`, `clickable(tap)`.

Colours are `#RRGGBB`, `#RRGGBBAA` or a theme token: `bg`, `fg`, `accent`, `muted`.

Text is cleaned so it can't become a binding or a link: `{{` is split, dots in anything that
looks like a domain are swapped for a lookalike, control characters are removed and text is cut
at 120 characters.

Limits per tree: 80 nodes, depth 8, 10 children per container. See [TREE.md](TREE.md) for every
other bound.

## Taps

`Modifier.clickable(tap)` or a button's `onClick` takes one of:

| Tap | What it does |
| --- | --- |
| `action(name, args?)` | Runs `actions[name](ctx, args)` and draws again. `args` is a small object (256 characters as JSON). |
| `sheet({ title, text, rows })` | The host app shows a small details sheet. |
| `openApp({ android, ios, title })` | Opens another app: an Android package id, an iOS URL scheme. |
| `openWidget()` | Opens the widget in the host app. |
| `noTap()` | Taps do nothing. |

## Params

`params` declare what people can change in an editor without touching code. Hosts show a form
from `__dotspec.inspect()` and pass the chosen values in `ctx.params`; a missing or bad value
falls back to the default.

| Param | Value | Options |
| --- | --- | --- |
| `Param.text(default, o)` | string | `max` (default 40) |
| `Param.color(default, o)` | hex or theme token | |
| `Param.toggle(default, o)` | boolean | |
| `Param.number(default, o)` | number | `min`, `max`, `step` |
| `Param.choice(default, options, o)` | one option's `value` | `options` is `[{ value, label }]` or a list of strings |
| `Param.date(default, o)` | `YYYY-MM-DD` | |
| `Param.zone(default, o)` | IANA zone like `Asia/Dubai` | |
| `Param.icon(default, o)` | icon name | |

Every param takes `label` and `help`. A widget has at most 24 params, and a choice at most 12 options.

## ctx

| Field | What it is |
| --- | --- |
| `size`, `width`, `height` | The size being drawn and its size in dp/points. |
| `now`, `zone`, `time` | Epoch ms, the zone, and its date parts: `year`, `month`, `day`, `hour`, `minute`, `second`, `weekday` (1 = Monday), `hm`, `hour12`, `pm`, `date` (`YYYY-MM-DD`), `weekdayName`, `weekdayShort`, `monthName`, `monthShort`, `dayOfYear`, `daysInMonth`, `daysInYear`, `dayProgress`, `monthProgress`, `yearProgress`, `offset`. |
| `at(ms, zone?)` | The same parts for another moment or zone. |
| `daysUntil(date)`, `daysSince(date)`, `nextDate("MM-DD")` | Whole days, by the calendar in `zone`. |
| `lang`, `locale`, `names` | Language (`en`, `ml`, `hi`, `ta`) and its weekday and month names; `Names` has them all. |
| `dark`, `fontScale`, `platform`, `inApp` | How and where it is drawn. |
| `params`, `state` | Param values and the widget's state. |
| `system`, `battery` | Phone data the widget listed in `uses`. |
| `weather`, `quote` | Host-supplied data when listed in `uses`. |
| `loadError` | Why the last `load` failed, if it did. |

Helpers: `pad2(n)`, `formatNumber(n, decimals)` (thousands separators), `console.log`, and
`fetch(url, { headers })` in `load` only, which returns `{ status, ok, text(), json() }` for
hosts listed in `hosts` (https, GET, no redirects, no cookies, 256 KB, 4 per load).

There is no `Intl`; dates come from `ctx.time` and `ctx.at`, which the host computes.

## Phone data

A widget lists what it reads in `uses`; it gets nothing else. Nothing here needs a runtime
permission prompt.

| Capability | `ctx.system` field | Android | iPhone |
| --- | --- | --- | --- |
| `battery` | `battery`: `level`, `fraction`, `charging`, `plugged`, `saver` | Yes | Yes (widget extensions may get none) |
| `storage` | `storage`: `totalBytes`, `freeBytes`, `usedBytes`, `usedFraction` | Yes | Yes |
| `memory` | `memory`: `totalBytes`, `availBytes`, `usedFraction`, `low` | Yes | Total only |
| `network` | `network`: `connected`, `type`, `metered`, `vpn` | Yes | Yes |
| `power` | `power`: `saver`, `thermal` | Yes | Yes |
| `device` | `device`: `platform`, `model`, `os`, `osVersion`, `uptimeMs` | Yes | Yes |
| `audio` | `audio`: `ringer`, `volume` | Yes | No |
| `alarm` | `alarm`: next alarm `at`, `label` | Yes | No |
| `dnd` | `dnd`: `on` | Yes | No |
| `weather`, `quote` | `ctx.weather`, `ctx.quote` | From the host app | From the host app |
| `location` | Reserved | No | No |

Widgets must handle a missing field (`ctx.system.battery` can be `undefined`).

## How hosts run widgets

1. **Install:** `inspect()` reads the widget's name, sizes, params, uses, hosts, actions and
   initial state. Hosts store the source, param values and state.
2. **Draw:** `render()` per size, with `ctx` from the host. The tree is validated and cached
   (Android: a file per widget and size; iOS: timeline entries). Home screens draw the cache.
3. **Act:** a tap on `action(...)` runs `action()`, saves the new state, draws again. Android
   uses Glance `ActionCallback`; iOS 17 uses `Button(intent:)` with an App Intent.
4. **Refresh:** `load()` every `refresh` minutes (WorkManager on Android, the timeline on iOS),
   and redraws at each `timeline()` moment (AlarmManager on Android, timeline entries on iOS).

Limits: QuickJS gets 16 MB of memory, 512 KB of stack, 2 s per call and 15 s per load, and
bytecode is cached. JavaScriptCore on iOS has no public memory or time limit, so the Swift
runtime runs each call on its own queue and stops waiting after 2 s; servers should check
widgets with the QuickJS checker (`dotspec::js::check`) before they reach phones.

## Old JSON widgets

`js/legacy.js` (`LegacyWidgets.toJs` in Kotlin, `LegacyWidgets.toJS` in Swift,
`dotspec::js::to_js` in Rust) converts v1, v2 and v3 JSON widgets to JavaScript. Text and
progress come out the same; live clocks stay live. Games and html pages can't be converted and
become a note in the widget.
