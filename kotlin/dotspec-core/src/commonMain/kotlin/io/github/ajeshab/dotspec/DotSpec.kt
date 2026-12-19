package io.github.ajeshab.dotspec

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * DotSpec: a small, versioned JSON layout tree that describes one home-screen widget.
 * It is data, never code: every platform draws it with its own native renderer
 * (Glance on Android, SwiftUI in the iOS widget extension, Compose in the app).
 */
@Serializable
@Doc("A home-screen widget. Data only: a layout tree, a theme and whitelisted data sources.")
data class DotSpec(
    @Range(Limits.V1, Limits.VERSION)
    @Doc("DotSpec schema version: 1, 2 or 3. Version 2 adds charts, grids, dot-matrix text, analog clocks, images, gradients, borders, games and more icons. Version 3 adds games described as rules.")
    val v: Int = Limits.V1,
    @Doc("Widget size on the home screen: small 2x2, medium 4x2, large 4x4.")
    val size: WidgetSize,
    val theme: Theme = Theme(),
    @MaxItems(Limits.MAX_DATA_SOURCES)
    @Doc("Named data sources. Keys are lowercase ids used in bindings, e.g. {\"onam\": {\"source\": \"countdown\", ...}} gives {{onam.days}}.")
    val data: Map<String, DataSource> = emptyMap(),
    val root: Node,
    @Doc("v3: what a tap on the widget does, where no tapped container says otherwise. Without it the host app opens the widget.") val tap: TapAction? = null,
)

/** v3: what a tap does. */
@Serializable
enum class TapKind {
    /** Open the widget in the host app (the default). */
    @SerialName("open") OPEN,
    /** Show a small sheet in the host app with a title, a line of text and up to 6 rows. */
    @SerialName("sheet") SHEET,
    /** Open another app: an Android package or an iOS URL scheme. */
    @SerialName("app") APP,
    /** Nothing happens. */
    @SerialName("none") NONE,
}

@Serializable
@Doc("v3: one label and value in a tap sheet. Both may contain bindings.")
data class SheetRow(
    @MaxLen(Limits.SHEET_LABEL_MAX) val label: String,
    @MaxLen(Limits.SHEET_LABEL_MAX) val value: String,
)

@Serializable
@Doc("v3: what a tap does: open (the widget in the host app), sheet (a small sheet with details), app (another app) or none. Never a web address.")
data class TapAction(
    @SerialName("do") val kind: TapKind = TapKind.OPEN,
    @MaxLen(Limits.SHEET_TITLE_MAX) @Doc("sheet: the title. app: the app's name, shown if it isn't installed.") val title: String? = null,
    @MaxLen(Limits.TEXT_MAX_LEN) @Doc("sheet: a line of text. Bindings allowed.") val text: String? = null,
    @MaxItems(Limits.SHEET_MAX_ROWS) @Doc("sheet: up to 6 label and value rows.") val rows: List<SheetRow> = emptyList(),
    @Pattern(Limits.ANDROID_PACKAGE) @Doc("app: Android package id, e.g. com.spotify.music.") val android: String? = null,
    @Pattern(Limits.IOS_SCHEME) @Doc("app: iOS URL scheme without :// , e.g. spotify.") val ios: String? = null,
)

@Serializable
enum class WidgetSize(val columns: Int, val rows: Int) {
    @SerialName("small") SMALL(2, 2),
    @SerialName("medium") MEDIUM(4, 2),
    @SerialName("large") LARGE(4, 4);

    val id: String get() = name.lowercase()
}

@Serializable
@Doc("Colours and font shared by the whole widget. Nodes refer to colours by token: bg, fg, accent, muted.")
data class Theme(
    @Pattern(Limits.HEX_COLOR) val bg: String = "#101014",
    @Pattern(Limits.HEX_COLOR) val fg: String = "#F5F5F0",
    @Pattern(Limits.HEX_COLOR) val accent: String = "#FF4D2E",
    @Pattern(Limits.HEX_COLOR) val muted: String = "#8A8A90",
    val font: FontToken = FontToken.SANS,
    @Range(0, Limits.RADIUS_MAX) val radius: Int = 24,
    @Doc("v2: draw the whole widget fully rounded, so a small widget becomes a circle. iOS keeps the system widget shape.") val pill: Boolean = false,
)

@Serializable
enum class FontToken {
    @SerialName("sans") SANS,
    @SerialName("serif") SERIF,
    @SerialName("mono") MONO,
    @SerialName("condensed") CONDENSED,
    @SerialName("noto_sans_malayalam") MALAYALAM,
    @SerialName("noto_sans_devanagari") DEVANAGARI,
    @SerialName("noto_sans_tamil") TAMIL,
}

/** Fixed text scale. Sizes are in sp (Android) / pt (iOS). */
@Serializable
enum class TextStyleToken(val sizeSp: Int, val weight: Int) {
    @SerialName("display") DISPLAY(44, 300),
    @SerialName("headline") HEADLINE(28, 500),
    @SerialName("title") TITLE(20, 600),
    @SerialName("body") BODY(15, 400),
    @SerialName("caption") CAPTION(12, 500),
    @SerialName("label") LABEL(11, 700),
}

@Serializable
enum class Align {
    @SerialName("start") START,
    @SerialName("center") CENTER,
    @SerialName("end") END,
}

@Serializable
enum class StackAlign(val horizontal: Align, val vertical: Align) {
    @SerialName("top_start") TOP_START(Align.START, Align.START),
    @SerialName("top") TOP(Align.CENTER, Align.START),
    @SerialName("top_end") TOP_END(Align.END, Align.START),
    @SerialName("start") START(Align.START, Align.CENTER),
    @SerialName("center") CENTER(Align.CENTER, Align.CENTER),
    @SerialName("end") END(Align.END, Align.CENTER),
    @SerialName("bottom_start") BOTTOM_START(Align.START, Align.END),
    @SerialName("bottom") BOTTOM(Align.CENTER, Align.END),
    @SerialName("bottom_end") BOTTOM_END(Align.END, Align.END),
}

/** Explicit text weight (v2). Overrides the weight of the text style. */
@Serializable
enum class FontWeightToken(val value: Int) {
    @SerialName("thin") THIN(100),
    @SerialName("light") LIGHT(300),
    @SerialName("regular") REGULAR(400),
    @SerialName("medium") MEDIUM(500),
    @SerialName("semibold") SEMIBOLD(600),
    @SerialName("bold") BOLD(700),
    @SerialName("black") BLACK(900),
}

@Serializable
enum class ProgressKind {
    @SerialName("bar") BAR,
    @SerialName("ring") RING,
    /** v2: an open ring (a gauge) with the gap at the bottom. */
    @SerialName("arc") ARC,
}

/** v2 chart kinds. */
@Serializable
enum class ChartKind {
    @SerialName("bar") BAR,
    @SerialName("line") LINE,
    @SerialName("area") AREA,
}

/** v2: how grid cells and dot-matrix dots are drawn. */
@Serializable
enum class CellShape {
    @SerialName("dot") DOT,
    @SerialName("square") SQUARE,
}

/** v2: the games a game node can play. */
@Serializable
enum class GameKind {
    @SerialName("snake") SNAKE,
    @SerialName("shooter") SHOOTER,
}

/** v2: analog clock tick marks. */
@Serializable
enum class TickKind {
    @SerialName("none") NONE,
    @SerialName("hours") HOURS,
    @SerialName("minutes") MINUTES,
}

/** v2: how an image fills its box. */
@Serializable
enum class ImageFit {
    @SerialName("cover") COVER,
    @SerialName("contain") CONTAIN,
}

@Serializable
@Doc("v2: a linear gradient. angle follows CSS: 0 runs bottom to top, 90 left to right, 180 top to bottom.")
data class Gradient(
    @MaxItems(Limits.GRADIENT_MAX_COLORS) @Doc("2 or 3 colours: theme tokens or hex.") val colors: List<String>,
    @Range(0, 359) val angle: Int = 180,
)

@Serializable
enum class ShapeKind {
    @SerialName("dot") DOT,
    @SerialName("line") LINE,
    @SerialName("rect") RECT,
}

// ---------------------------------------------------------------------------------------------
// Data sources

@Serializable
@JsonClassDiscriminator("source")
sealed class DataSource

@Serializable
@SerialName("countdown")
@Doc("Days left until a date. Bindings: days, weeks, label, date, progress (needs from).")
data class CountdownSource(
    @Pattern(Limits.ISO_DATE) @Doc("Target date, YYYY-MM-DD.") val to: String,
    @Pattern(Limits.ISO_DATE) @Doc("Optional start date, YYYY-MM-DD, used for progress.") val from: String? = null,
    @MaxLen(Limits.LABEL_MAX_LEN) val label: String? = null,
) : DataSource()

@Serializable
@SerialName("clock")
@Doc("A clock in another time zone. Bindings: hm, hm12, ampm, weekday_short, label.")
data class ClockSource(
    @MaxLen(40) @Doc("IANA time zone id, e.g. Asia/Dubai.") val tz: String,
    @MaxLen(24) val label: String? = null,
) : DataSource()

// ---------------------------------------------------------------------------------------------
// Nodes. Shared optional fields:
//   grow: take the remaining space along the parent's main axis.
//   fill: stretch across the parent's cross axis (full width inside a column).

@Serializable
sealed class Node {
    abstract val grow: Boolean
    abstract val fill: Boolean
}

/** Container nodes: column, row, stack. */
sealed interface ContainerNode {
    val children: List<Node>
    val padding: Int
    val bg: String?
    val radius: Int
    // v2 styling
    val padTop: Int?
    val padBottom: Int?
    val padStart: Int?
    val padEnd: Int?
    val gradient: Gradient?
    val border: String?
    val borderWidth: Int
    val pill: Boolean
    val width: Int?
    val height: Int?
    // v3
    val tap: TapAction?
}

/** Padding on each side after per-side overrides: top, end, bottom, start. */
data class Insets(val top: Int, val end: Int, val bottom: Int, val start: Int)

val ContainerNode.insets: Insets
    get() = Insets(padTop ?: padding, padEnd ?: padding, padBottom ?: padding, padStart ?: padding)

@Serializable
@SerialName("column")
@Doc("Vertical stack of children. align: cross-axis (horizontal). arrange: main-axis (vertical).")
data class ColumnNode(
    @MaxItems(Limits.MAX_CHILDREN) override val children: List<Node>,
    @Range(0, Limits.PADDING_MAX) override val padding: Int = 0,
    @Range(0, Limits.GAP_MAX) val gap: Int = 0,
    val align: Align = Align.START,
    val arrange: Align = Align.START,
    @Pattern(Limits.COLOR_REF) override val bg: String? = null,
    @Range(0, Limits.RADIUS_MAX) override val radius: Int = 0,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: top padding, overrides padding.") override val padTop: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: bottom padding, overrides padding.") override val padBottom: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: start (left in LTR) padding, overrides padding.") override val padStart: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: end (right in LTR) padding, overrides padding.") override val padEnd: Int? = null,
    @Doc("v2: background gradient, drawn instead of bg.") override val gradient: Gradient? = null,
    @Pattern(Limits.COLOR_REF) @Doc("v2: border colour.") override val border: String? = null,
    @Range(Limits.BORDER_MIN, Limits.BORDER_MAX) @Doc("v2: border width, used with border.") override val borderWidth: Int = 1,
    @Doc("v2: fully rounded ends; a square box becomes a circle.") override val pill: Boolean = false,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed width.") override val width: Int? = null,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed height.") override val height: Int? = null,
    @Doc("v3: what a tap on this box does. Android home screens and iOS medium and large widgets honour it; iOS small widgets use the widget's tap.") override val tap: TapAction? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node(), ContainerNode

@Serializable
@SerialName("row")
@Doc("Horizontal stack of children. align: cross-axis (vertical). arrange: main-axis (horizontal).")
data class RowNode(
    @MaxItems(Limits.MAX_CHILDREN) override val children: List<Node>,
    @Range(0, Limits.PADDING_MAX) override val padding: Int = 0,
    @Range(0, Limits.GAP_MAX) val gap: Int = 0,
    val align: Align = Align.CENTER,
    val arrange: Align = Align.START,
    @Pattern(Limits.COLOR_REF) override val bg: String? = null,
    @Range(0, Limits.RADIUS_MAX) override val radius: Int = 0,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: top padding, overrides padding.") override val padTop: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: bottom padding, overrides padding.") override val padBottom: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: start (left in LTR) padding, overrides padding.") override val padStart: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: end (right in LTR) padding, overrides padding.") override val padEnd: Int? = null,
    @Doc("v2: background gradient, drawn instead of bg.") override val gradient: Gradient? = null,
    @Pattern(Limits.COLOR_REF) @Doc("v2: border colour.") override val border: String? = null,
    @Range(Limits.BORDER_MIN, Limits.BORDER_MAX) @Doc("v2: border width, used with border.") override val borderWidth: Int = 1,
    @Doc("v2: fully rounded ends; a square box becomes a circle.") override val pill: Boolean = false,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed width.") override val width: Int? = null,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed height.") override val height: Int? = null,
    @Doc("v3: what a tap on this box does. Android home screens and iOS medium and large widgets honour it; iOS small widgets use the widget's tap.") override val tap: TapAction? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node(), ContainerNode

@Serializable
@SerialName("stack")
@Doc("Children drawn on top of each other, first child at the back.")
data class StackNode(
    @MaxItems(Limits.MAX_CHILDREN) override val children: List<Node>,
    @Range(0, Limits.PADDING_MAX) override val padding: Int = 0,
    val align: StackAlign = StackAlign.CENTER,
    @Pattern(Limits.COLOR_REF) override val bg: String? = null,
    @Range(0, Limits.RADIUS_MAX) override val radius: Int = 0,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: top padding, overrides padding.") override val padTop: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: bottom padding, overrides padding.") override val padBottom: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: start (left in LTR) padding, overrides padding.") override val padStart: Int? = null,
    @Range(0, Limits.PADDING_MAX) @Doc("v2: end (right in LTR) padding, overrides padding.") override val padEnd: Int? = null,
    @Doc("v2: background gradient, drawn instead of bg.") override val gradient: Gradient? = null,
    @Pattern(Limits.COLOR_REF) @Doc("v2: border colour.") override val border: String? = null,
    @Range(Limits.BORDER_MIN, Limits.BORDER_MAX) @Doc("v2: border width, used with border.") override val borderWidth: Int = 1,
    @Doc("v2: fully rounded ends; a square box becomes a circle.") override val pill: Boolean = false,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed width.") override val width: Int? = null,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) @Doc("v2: fixed height.") override val height: Int? = null,
    @Doc("v3: what a tap on this box does. Android home screens and iOS medium and large widgets honour it; iOS small widgets use the widget's tap.") override val tap: TapAction? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node(), ContainerNode

@Serializable
@SerialName("spacer")
@Doc("Empty space. Without size it grows to fill the remaining space.")
data class SpacerNode(
    @Range(0, Limits.SPACER_MAX) val size: Int? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("text")
@Doc("Text. value may contain bindings like {{time.hm}} or {{onam.days}}.")
data class TextNode(
    @MaxLen(Limits.TEXT_MAX_LEN) val value: String,
    val style: TextStyleToken = TextStyleToken.BODY,
    @Pattern(Limits.COLOR_REF) val color: String = "fg",
    val align: Align = Align.START,
    @Range(Limits.MAX_LINES_MIN, Limits.MAX_LINES_MAX) val maxLines: Int = 2,
    val font: FontToken? = null,
    @Doc("v2: font weight, overrides the style's weight.") val weight: FontWeightToken? = null,
    @Range(Limits.TEXT_SIZE_MIN, Limits.TEXT_SIZE_MAX) @Doc("v2: font size, overrides the style's size.") val size: Int? = null,
    @Doc("v2: strike through, e.g. a done checklist item.") val strike: Boolean = false,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("icon")
@Doc("An icon from the bundled set, or {{weather.icon}}. v2 adds more icons.")
data class IconNode(
    @Pattern(Limits.ICON_REF) val name: String,
    @Range(Limits.ICON_MIN, Limits.ICON_MAX) val size: Int = 24,
    @Pattern(Limits.COLOR_REF) val color: String = "fg",
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("progress")
@Doc("A bar, ring or arc (v2). value is a number from 0 to 1, or a numeric binding such as {{battery.fraction}}.")
data class ProgressNode(
    @Pattern(Limits.PROGRESS_VALUE) val value: String,
    val kind: ProgressKind = ProgressKind.BAR,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Pattern(Limits.COLOR_REF) val track: String = "muted",
    @Range(Limits.RING_MIN, Limits.RING_MAX) @Doc("Ring diameter.") val size: Int = 48,
    @Range(Limits.THICKNESS_MIN, Limits.THICKNESS_MAX) val thickness: Int = 6,
    @Range(0, Limits.SEGMENTS_MAX) @Doc("v2: split into this many segments; 0 draws one continuous piece.") val segments: Int = 0,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("shape")
@Doc("A dot, line or rounded rectangle. size is the dot diameter or line thickness.")
data class ShapeNode(
    val shape: ShapeKind = ShapeKind.DOT,
    @Range(Limits.SHAPE_SIZE_MIN, Limits.SHAPE_SIZE_MAX) val size: Int = 8,
    @Range(Limits.RECT_MIN, Limits.RECT_MAX) val width: Int? = null,
    @Range(Limits.RECT_MIN, Limits.RECT_MAX) val height: Int? = null,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Range(0, Limits.RADIUS_MAX) val radius: Int = 0,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()


@Serializable
@SerialName("chart")
@Doc("v2: a bar, line or area chart of fixed values. Without width it fills the available width.")
data class ChartNode(
    val kind: ChartKind = ChartKind.BAR,
    @MaxItems(Limits.CHART_MAX_VALUES) @Doc("2 to 32 values, 0 or more. Bars grow from 0.") val values: List<Double>,
    @Doc("Top of the scale; defaults to the largest value.") val max: Double? = null,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Pattern(Limits.COLOR_REF) @Doc("Bars that are not highlighted, when highlight is set.") val dim: String = "muted",
    @Pattern(Limits.COLOR_REF) @Doc("Optional colour behind each bar, up to the top of the scale.") val track: String? = null,
    @Range(0, Limits.CHART_MAX_VALUES - 1) @Doc("Index of one bar or point to draw in color; the rest use dim.") val highlight: Int? = null,
    @Range(Limits.CHART_SIZE_MIN, Limits.CHART_SIZE_MAX) val height: Int = 64,
    @Range(Limits.CHART_SIZE_MIN, Limits.BOX_MAX) val width: Int? = null,
    @Range(0, Limits.CHART_GAP_MAX) @Doc("Gap between bars.") val gap: Int = 3,
    @Range(0, Limits.CHART_RADIUS_MAX) @Doc("Bar corner radius.") val radius: Int = 2,
    @Range(Limits.LINE_MIN, Limits.LINE_MAX) @Doc("Line thickness for line and area.") val thickness: Int = 2,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("grid")
@Doc("v2: a grid of dots or squares: heatmaps, streaks, year progress. Use values (0 to 1 per cell, row by row) or progress (fills the first cells).")
data class GridNode(
    @Range(1, Limits.GRID_ROWS_MAX) val rows: Int,
    @Range(1, Limits.GRID_COLS_MAX) val cols: Int,
    @MaxItems(Limits.GRID_MAX_CELLS) @Doc("Level of each cell from 0 to 1, row by row. Missing cells are 0.") val values: List<Double>? = null,
    @Pattern(Limits.PROGRESS_VALUE) @Doc("Fraction of cells to fill from the first one: a number from 0 to 1 or a numeric binding like {{date.year_progress}}.") val progress: String? = null,
    @Range(Limits.CELL_MIN, Limits.CELL_MAX) val cell: Int = 6,
    @Range(0, Limits.CELL_GAP_MAX) val gap: Int = 3,
    val shape: CellShape = CellShape.DOT,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Pattern(Limits.COLOR_REF) @Doc("Colour of empty cells.") val track: String = "muted",
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("dotmatrix")
@Doc("v2: text drawn as a 5x7 dot-matrix display. Digits, A to Z (lowercase shows as uppercase), space and : . , - + / % ' ! ? # and the degree sign. Bindings allowed.")
data class DotMatrixNode(
    @MaxLen(Limits.DOTMATRIX_MAX_LEN) val value: String,
    @Range(Limits.DOT_MIN, Limits.DOT_MAX) @Doc("Dot diameter.") val dot: Int = 3,
    @Range(0, Limits.DOT_GAP_MAX) @Doc("Space between dots.") val gap: Int = 1,
    val shape: CellShape = CellShape.DOT,
    @Pattern(Limits.COLOR_REF) val color: String = "fg",
    @Pattern(Limits.COLOR_REF) @Doc("Optional colour of unlit dots.") val off: String? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("clock")
@Doc("v2: a live analog clock. zone names a clock data source for another time zone.")
data class ClockNode(
    @Range(Limits.CLOCK_MIN, Limits.CLOCK_MAX) val size: Int = 96,
    @Pattern(Limits.COLOR_REF) @Doc("Optional face colour.") val face: String? = null,
    @Pattern(Limits.COLOR_REF) val hands: String = "fg",
    @Pattern(Limits.COLOR_REF) @Doc("Minute hand and centre dot.") val accent: String = "accent",
    val ticks: TickKind = TickKind.HOURS,
    @Pattern(Limits.COLOR_REF) val tickColor: String = "muted",
    @Pattern(Limits.DATA_KEY) val zone: String? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("game")
@Doc("v2: a small game on a dot board, with its score and buttons under the board. v2 plays a built-in kind (snake or shooter); v3 can describe a whole game in rules instead. Apps run it in real time; home-screen widgets move one step per button tap where the platform allows taps (Android, iOS 17). At most one per widget.")
data class GameNode(
    @Doc("A built-in game: snake or shooter. Use kind or rules (v3), not both.") val kind: GameKind? = null,
    @Doc("v3: the whole game as data: things, the player, spawns, hits and how to win or lose. Use kind or rules, not both.") val rules: GameRules? = null,
    @Range(Limits.GAME_COLS_MIN, Limits.GAME_COLS_MAX) @Doc("Board width in cells.") val cols: Int = 12,
    @Range(Limits.GAME_ROWS_MIN, Limits.GAME_ROWS_MAX) @Doc("Board height in cells.") val rows: Int = 8,
    @Range(Limits.CELL_MIN, Limits.CELL_MAX) val cell: Int = 6,
    @Range(0, Limits.CELL_GAP_MAX) val gap: Int = 2,
    val shape: CellShape = CellShape.DOT,
    @Pattern(Limits.COLOR_REF) @Doc("The snake, or the ship and its shots (built-in kinds).") val color: String = "accent",
    @Pattern(Limits.COLOR_REF) @Doc("Food, or enemies (built-in kinds).") val target: String = "fg",
    @Pattern(Limits.COLOR_REF) @Doc("Colour of empty cells.") val track: String = "muted",
    @Range(Limits.GAME_SPEED_MIN, Limits.GAME_SPEED_MAX) @Doc("How fast the game runs in apps, 1 (slow) to 10.") val speed: Int = 5,
    @Doc("Show the score and buttons under the board.") val controls: Boolean = true,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

// ---------------------------------------------------------------------------------------------
// v3 game rules. A game is a board of cells holding things. One thing is the player; others
// are placed by spawns, move on their own, and react to each other through hits. Everything is
// declarative and bounded: no expressions, no loops, a fixed list of actions.

/** v3: a direction on the board. */
@Serializable
enum class GameDir(val dx: Int, val dy: Int) {
    @SerialName("up") UP(0, -1),
    @SerialName("down") DOWN(0, 1),
    @SerialName("left") LEFT(-1, 0),
    @SerialName("right") RIGHT(1, 0),
}

/** v3: how the player is controlled. */
@Serializable
enum class GameControl {
    /** Keeps moving on its own; buttons turn it (snake). */
    @SerialName("steer") STEER,
    /** Moves one cell per button press (a ship, a paddle, a frog). */
    @SerialName("step") STEP,
}

/** v3: which directions the player's buttons move it in. */
@Serializable
enum class GameAxis {
    @SerialName("both") BOTH,
    @SerialName("x") X,
    @SerialName("y") Y,
}

/** v3: what happens when something reaches the edge of the board. */
@Serializable
enum class GameEdge {
    /** Things only: it leaves the board. */
    @SerialName("remove") REMOVE,
    /** Comes back on the other side. */
    @SerialName("wrap") WRAP,
    /** Things only: turns back. */
    @SerialName("bounce") BOUNCE,
    /** Stays where it is. */
    @SerialName("stop") STOP,
    /** Player only: the game is lost. */
    @SerialName("lose") LOSE,
}

/** v3: where a spawn puts things. */
@Serializable
enum class SpawnAt {
    @SerialName("random") RANDOM,
    @SerialName("top") TOP,
    @SerialName("bottom") BOTTOM,
    @SerialName("left") LEFT,
    @SerialName("right") RIGHT,
    @SerialName("cells") CELLS,
    @SerialName("area") AREA,
}

/** v3: what a hit does. a and b are the two things that met. */
@Serializable
enum class HitAction {
    @SerialName("remove_a") REMOVE_A,
    @SerialName("remove_b") REMOVE_B,
    @SerialName("score") SCORE,
    @SerialName("grow") GROW,
    @SerialName("life") LIFE,
    @SerialName("lose") LOSE,
    @SerialName("win") WIN,
    @SerialName("bounce_a") BOUNCE_A,
    @SerialName("bounce_b") BOUNCE_B,
    @SerialName("reset") RESET,
}

@Serializable
@Doc("v3: a thing moves by dx and dy (each -1, 0 or 1) once every few ticks.")
data class GameMotion(
    @Range(-1, 1) val dx: Int = 0,
    @Range(-1, 1) val dy: Int = 0,
    @Range(1, Limits.GAME_EVERY_MAX) @Doc("Move once every this many ticks.") val every: Int = 1,
)

@Serializable
@Doc("v3: one kind of thing on the board, with how it looks and moves.")
data class GameThing(
    @Pattern(Limits.DATA_KEY) @Doc("Name used by the player, spawns and hits. Not top, bottom, left or right.") val id: String,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Doc("dot or square; defaults to the board's shape.") val shape: CellShape? = null,
    @Doc("0.1 to 1.") val opacity: Double = 1.0,
    @Doc("How it moves on its own. Without move it stays put.") val move: GameMotion? = null,
    @Doc("At the edge: remove, wrap, bounce or stop.") val edge: GameEdge = GameEdge.REMOVE,
)

@Serializable
@Doc("v3: cells that follow the player, like a snake's body.")
data class GameTail(
    @Pattern(Limits.DATA_KEY) val thing: String,
    @Range(0, Limits.GAME_TAIL_MAX) @Doc("Cells at the start.") val length: Int = 2,
)

@Serializable
@Doc("v3: extra cells drawn around the player, like a ship's wings or a wide paddle.")
data class GameBody(
    @Pattern(Limits.DATA_KEY) val thing: String,
    @MaxItems(Limits.GAME_BODY_MAX) @Doc("Offsets [dx, dy] from the player, each -2 to 2.") val cells: List<List<Int>>,
)

@Serializable
@Doc("v3: the fire button launches this thing from the player; it moves by its own move.")
data class GameFire(
    @Pattern(Limits.DATA_KEY) val thing: String,
    @Range(1, Limits.GAME_FIRE_MAX) @Doc("At most this many in flight.") val max: Int = 3,
)

@Serializable
@Doc("v3: the thing the buttons control.")
data class GamePlayer(
    @Pattern(Limits.DATA_KEY) val thing: String,
    @Doc("Start column; negative counts from the right (-1 is the last). Defaults to the middle.") val x: Int? = null,
    @Doc("Start row; negative counts from the bottom (-1 is the last). Defaults to the middle.") val y: Int? = null,
    @Doc("steer keeps moving and turns on a button; step moves one cell per press.") val control: GameControl = GameControl.STEER,
    @Doc("Steer: the starting direction.") val dir: GameDir = GameDir.RIGHT,
    @Range(1, Limits.GAME_EVERY_MAX) @Doc("Steer: move once every this many ticks.") val every: Int = 1,
    @Doc("Which buttons it has: both (4 arrows), x (left and right) or y (up and down).") val axis: GameAxis = GameAxis.BOTH,
    @Doc("At the edge: wrap, stop or lose.") val edge: GameEdge = GameEdge.STOP,
    @Doc("Steer: allow turning straight back. Never when it has a tail.") val reverse: Boolean = false,
    val tail: GameTail? = null,
    val body: GameBody? = null,
    val fire: GameFire? = null,
    @Range(0, Limits.GAME_EVERY_MAX) @Doc("Falls one row every this many ticks (gravity); 0 means never.") val fall: Int = 0,
    @Range(1, Limits.GAME_JUMP_MAX) @Doc("Step: cells moved by the up button.") val jump: Int = 1,
)

@Serializable
@Doc("v3: a rectangle of cells. x and y may be negative to count from the right or bottom.")
data class GameArea(val x: Int = 0, val y: Int = 0, @Range(1, Limits.GAME_COLS_MAX) val w: Int, @Range(1, Limits.GAME_ROWS_MAX) val h: Int)

@Serializable
@Doc("v3: puts things on the board: at the start, every few ticks, or whenever fewer than keep are left.")
data class GameSpawn(
    @Pattern(Limits.DATA_KEY) val thing: String,
    @Doc("random free cell, a free cell on one edge (top, bottom, left, right), one of cells, or inside area.") val at: SpawnAt = SpawnAt.RANDOM,
    @Range(0, Limits.GAME_SPAWN_START_MAX) @Doc("How many at the start. For cells and area, defaults to all of them.") val start: Int? = null,
    @Range(0, Limits.GAME_SPAWN_EVERY_MAX) @Doc("One more every this many ticks; 0 means never.") val every: Int = 0,
    @Range(0, Limits.GAME_KEEP_MAX) @Doc("Keep at least this many on the board.") val keep: Int = 0,
    @Range(1, Limits.GAME_MAX_ENTITIES) @Doc("Never more than this many on the board.") val max: Int = Limits.GAME_MAX_ENTITIES,
    @MaxItems(Limits.GAME_SPAWN_CELLS_MAX) @Doc("For at cells: [x, y] pairs, negative counts from the right or bottom.") val cells: List<List<Int>>? = null,
    @Doc("For at area.") val area: GameArea? = null,
)

@Serializable
@Doc("v3: when a meets b (or b is an edge: top, bottom, left, right), do these actions.")
data class GameHit(
    @Pattern(Limits.DATA_KEY) val a: String,
    @Pattern(Limits.DATA_KEY) @Doc("A thing id, or top, bottom, left or right for a leaving the board there.") val b: String,
    @SerialName("do") @MaxItems(Limits.GAME_ACTIONS_MAX) @Doc("remove_a, remove_b, score, grow, life, lose, win, bounce_a, bounce_b, reset.") val actions: List<HitAction>,
    @Range(1, Limits.GAME_POINTS_MAX) @Doc("Points for score.") val points: Int = 1,
)

/** v3: a number in the game that a value rule watches. */
@Serializable
enum class GameValue {
    @SerialName("score") SCORE,
    @SerialName("tick") TICK,
    @SerialName("lives") LIVES,
    /** The length of the player's tail. */
    @SerialName("length") LENGTH,
}

@Serializable
@Doc("v3: a value rule. Once value reaches at (score, tick and length at or above it, lives at or below it), do the actions and change the settings given. Each rule fires once per game.")
data class GameWhen(
    val value: GameValue,
    @Range(0, Limits.GAME_WHEN_AT_MAX) val at: Int,
    @SerialName("do") @MaxItems(Limits.GAME_ACTIONS_MAX) @Doc("score, grow, life, lose, win or reset.") val actions: List<HitAction> = emptyList(),
    @Range(0, Limits.GAME_POINTS_MAX) @Doc("Points for score.") val points: Int = 1,
    @Range(Limits.GAME_SPEED_MIN, Limits.GAME_SPEED_MAX) @Doc("New speed in apps, 1 to 10.") val speed: Int? = null,
    @Range(0, Limits.GAME_MAX_SPAWNS - 1) @Doc("Index of a spawn whose every changes.") val spawn: Int? = null,
    @Range(0, Limits.GAME_SPAWN_EVERY_MAX) @Doc("The spawn's new every; 0 stops it.") val every: Int? = null,
)

@Serializable
@Doc("v3: a whole game described as data.")
data class GameRules(
    @MaxItems(Limits.GAME_MAX_THINGS) val things: List<GameThing>,
    val player: GamePlayer,
    @MaxItems(Limits.GAME_MAX_SPAWNS) val spawn: List<GameSpawn> = emptyList(),
    @MaxItems(Limits.GAME_MAX_HITS) val hits: List<GameHit> = emptyList(),
    @Range(1, Limits.GAME_LIVES_MAX) val lives: Int = 1,
    @Range(0, Limits.GAME_GOAL_MAX) @Doc("Win at this score; 0 means no goal.") val goal: Int = 0,
    @Pattern(Limits.DATA_KEY) @Doc("Win when none of this thing is left, e.g. bricks.") val clear: String? = null,
    @Range(0, Limits.GAME_SPAWN_EVERY_MAX) @Doc("One point every this many ticks survived; 0 means never.") val scoreEvery: Int = 0,
    @Range(0, Limits.GAME_GOAL_MAX) @Doc("In apps, one speed step faster every this many points; 0 means never.") val faster: Int = 0,
    @SerialName("when") @MaxItems(Limits.GAME_MAX_WHEN) @Doc("Value rules, e.g. at score 10 go faster or win.") val whenRules: List<GameWhen> = emptyList(),
)

@Serializable
@SerialName("image")
@Doc("v2: a picture the host app supplies under the key src (never a URL). Shows a muted box until the host has it.")
data class ImageNode(
    @Pattern(Limits.DATA_KEY) val src: String,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) val width: Int? = null,
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) val height: Int? = null,
    val fit: ImageFit = ImageFit.COVER,
    @Range(0, Limits.RADIUS_MAX) val radius: Int = 0,
    @Doc("Fully rounded: a square image becomes a circle (avatars).") val pill: Boolean = false,
    @Pattern(Limits.COLOR_REF) @Doc("Colour laid over the picture, usually with alpha like #00000066, so text on top stays readable.") val scrim: String? = null,
    @Range(0, Limits.BLUR_MAX) val blur: Int = 0,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("html")
@Doc("v3: a small web page (HTML, CSS and JS) that runs only inside the host app, offline and sandboxed. Home screens show the host's snapshot of it, or label.")
data class HtmlNode(
    @MaxLen(Limits.HTML_MAX) @Doc("Body markup. No script, iframe, form, link, meta or base tags; scripts go in js.") val html: String,
    @MaxLen(Limits.CSS_MAX) val css: String = "",
    @MaxLen(Limits.JS_MAX) @Doc("Script run after the page loads. It can call dotspec.tap({...}) with a tap action and read dotspec.theme; it has no network, storage or files.") val js: String = "",
    @Range(Limits.BOX_MIN, Limits.BOX_MAX) val height: Int? = null,
    @MaxLen(Limits.LABEL_MAX_LEN) @Doc("Shown on home screens until the host has a snapshot.") val label: String? = null,
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

/** Bundled icon set. Every platform ships these names; anything else is rejected. */
object Icons {
    /** The v1 set. */
    val v1: Set<String> = setOf(
        "sun", "moon", "cloud", "rain", "snow", "bolt", "drop",
        "battery", "heart", "star", "sparkle", "check", "clock", "calendar", "pin", "music",
    )

    /** Added in v2. */
    val v2: Set<String> = setOf(
        "play", "pause", "plus", "arrow_up", "arrow_down", "arrow_right", "circle", "check_circle",
        "flame", "mail", "wifi", "bell", "home", "lock", "person", "bed",
    )

    val names: Set<String> = v1 + v2

    fun forVersion(v: Int): Set<String> = if (v >= 2) names else v1
}

/** Walk every node depth-first, with its depth (root = 1). */
fun Node.walk(depth: Int = 1, visit: (node: Node, depth: Int) -> Unit) {
    visit(this, depth)
    if (this is ContainerNode) children.forEach { it.walk(depth + 1, visit) }
}
