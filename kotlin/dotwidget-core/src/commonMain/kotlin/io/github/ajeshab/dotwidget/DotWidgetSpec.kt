package io.github.ajeshab.dotwidget

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * The view tree a DotWidget widget draws. Widgets are JavaScript (see js/dotwidget.js): their
 * render(ctx) builds Compose-style UI that the runtime lowers to this tree, and every platform
 * draws the tree with its own native renderer (Glance on Android, SwiftUI in the iOS widget
 * extension, Compose in the app). The tree itself is data, never code, so hosts can cache it,
 * validate it and draw it without running any JavaScript.
 */
@Serializable
@Doc("A home-screen widget. Data only: a layout tree, a theme and whitelisted data sources.")
data class DotWidgetSpec(
    @Range(Limits.V1, Limits.VERSION)
    @Doc("DotWidget schema version: 1, 2 or 3. Version 2 adds charts, grids, dot-matrix text, analog clocks, images, gradients, borders, games and more icons. Version 3 adds games described as rules.")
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
    /** Runs one of the widget's JavaScript actions, then draws it again. */
    @SerialName("action") ACTION,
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
    @Pattern(Limits.ACTION_NAME) @Doc("action: the name of the widget's action to run.") val name: String? = null,
    @MaxLen(Limits.ACTION_ARGS_MAX) @Doc("action: its arguments, a JSON object as text.") val args: String? = null,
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
    @MaxItems(Limits.GRID_MAX_COLORS) @Doc("v3: a palette for boards. Each value is then a whole number: 0 is an empty cell, 1 the first colour, 2 the second and so on.") val colors: List<String>? = null,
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
