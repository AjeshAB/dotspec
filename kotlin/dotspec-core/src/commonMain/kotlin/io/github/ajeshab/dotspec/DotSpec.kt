package io.github.ajeshab.dotspec

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * DotSpec v1: a small, versioned JSON layout tree that describes one home-screen widget.
 * It is data, never code: every platform draws it with its own native renderer
 * (Glance on Android, SwiftUI in the iOS widget extension, Compose in the app).
 */
@Serializable
@Doc("A home-screen widget. Data only: a layout tree, a theme and whitelisted data sources.")
data class DotSpec(
    @Range(Limits.VERSION, Limits.VERSION)
    @Doc("DotSpec schema version. Always 1.")
    val v: Int = Limits.VERSION,
    @Doc("Widget size on the home screen: small 2x2, medium 4x2, large 4x4.")
    val size: WidgetSize,
    val theme: Theme = Theme(),
    @MaxItems(Limits.MAX_DATA_SOURCES)
    @Doc("Named data sources. Keys are lowercase ids used in bindings, e.g. {\"onam\": {\"source\": \"countdown\", ...}} gives {{onam.days}}.")
    val data: Map<String, DataSource> = emptyMap(),
    val root: Node,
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

@Serializable
enum class ProgressKind {
    @SerialName("bar") BAR,
    @SerialName("ring") RING,
}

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
}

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
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("icon")
@Doc("An icon from the bundled set, or {{weather.icon}}.")
data class IconNode(
    @Pattern(Limits.ICON_REF) val name: String,
    @Range(Limits.ICON_MIN, Limits.ICON_MAX) val size: Int = 24,
    @Pattern(Limits.COLOR_REF) val color: String = "fg",
    override val grow: Boolean = false,
    override val fill: Boolean = false,
) : Node()

@Serializable
@SerialName("progress")
@Doc("A bar or ring. value is a number from 0 to 1, or a numeric binding such as {{battery.fraction}}.")
data class ProgressNode(
    @Pattern(Limits.PROGRESS_VALUE) val value: String,
    val kind: ProgressKind = ProgressKind.BAR,
    @Pattern(Limits.COLOR_REF) val color: String = "accent",
    @Pattern(Limits.COLOR_REF) val track: String = "muted",
    @Range(Limits.RING_MIN, Limits.RING_MAX) @Doc("Ring diameter.") val size: Int = 48,
    @Range(Limits.THICKNESS_MIN, Limits.THICKNESS_MAX) val thickness: Int = 6,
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

/** Bundled icon set. Every platform ships these names; anything else is rejected. */
object Icons {
    val names: Set<String> = setOf(
        "sun", "moon", "cloud", "rain", "snow", "bolt", "drop",
        "battery", "heart", "star", "sparkle", "check", "clock", "calendar", "pin", "music",
    )
}

/** Walk every node depth-first, with its depth (root = 1). */
fun Node.walk(depth: Int = 1, visit: (node: Node, depth: Int) -> Unit) {
    visit(this, depth)
    if (this is ContainerNode) children.forEach { it.walk(depth + 1, visit) }
}
