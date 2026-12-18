//! DotSpec types (v1, v2 and v3). Mirrors kotlin/dotspec-core (Kotlin) field for field, with the same defaults,
//! and parses strictly: unknown keys and unknown node types are errors, like the Kotlin and Swift parsers.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct DotSpec {
    pub v: i32,
    pub size: WidgetSize,
    #[serde(default)]
    pub theme: Theme,
    #[serde(default, skip_serializing_if = "BTreeMap::is_empty")]
    pub data: BTreeMap<String, DataSource>,
    pub root: Node,
    /// v3: what a tap on the widget does, where no tapped container says otherwise.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tap: Option<TapAction>,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Hash)]
#[serde(rename_all = "lowercase")]
pub enum WidgetSize {
    Small,
    Medium,
    Large,
}

impl WidgetSize {
    pub fn as_str(self) -> &'static str {
        match self {
            WidgetSize::Small => "small",
            WidgetSize::Medium => "medium",
            WidgetSize::Large => "large",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields, default)]
pub struct Theme {
    pub bg: String,
    pub fg: String,
    pub accent: String,
    pub muted: String,
    pub font: FontToken,
    pub radius: i32,
    #[serde(skip_serializing_if = "is_false")]
    pub pill: bool,
}

impl Default for Theme {
    fn default() -> Self {
        Theme {
            bg: "#101014".into(),
            fg: "#F5F5F0".into(),
            accent: "#FF4D2E".into(),
            muted: "#8A8A90".into(),
            font: FontToken::Sans,
            radius: 24,
            pill: false,
        }
    }
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "snake_case")]
pub enum FontToken {
    #[default]
    Sans,
    Serif,
    Mono,
    Condensed,
    NotoSansMalayalam,
    NotoSansDevanagari,
    NotoSansTamil,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum TextStyleToken {
    Display,
    Headline,
    Title,
    #[default]
    Body,
    Caption,
    Label,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum Align {
    Start,
    Center,
    End,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "snake_case")]
pub enum StackAlign {
    TopStart,
    Top,
    TopEnd,
    Start,
    #[default]
    Center,
    End,
    BottomStart,
    Bottom,
    BottomEnd,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum ProgressKind {
    #[default]
    Bar,
    Ring,
    Arc,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum FontWeightToken {
    Thin,
    Light,
    Regular,
    Medium,
    Semibold,
    Bold,
    Black,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum ChartKind {
    #[default]
    Bar,
    Line,
    Area,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum CellShape {
    #[default]
    Dot,
    Square,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum TickKind {
    None,
    #[default]
    Hours,
    Minutes,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum ImageFit {
    #[default]
    Cover,
    Contain,
}

fn i180() -> i32 {
    180
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct Gradient {
    pub colors: Vec<String>,
    #[serde(default = "i180")]
    pub angle: i32,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum ShapeKind {
    #[default]
    Dot,
    Line,
    Rect,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(tag = "source", rename_all = "lowercase")]
pub enum DataSource {
    Countdown(CountdownSource),
    Clock(ClockSource),
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct CountdownSource {
    pub to: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub from: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub label: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ClockSource {
    pub tz: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub label: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Node {
    Column(ColumnNode),
    Row(RowNode),
    Stack(StackNode),
    Spacer(SpacerNode),
    Text(TextNode),
    Icon(IconNode),
    Progress(ProgressNode),
    Shape(ShapeNode),
    Chart(ChartNode),
    Grid(GridNode),
    Dotmatrix(DotMatrixNode),
    Clock(ClockNode),
    Game(GameNode),
    Image(ImageNode),
    Html(HtmlNode),
}

fn is_false(b: &bool) -> bool {
    !*b
}
fn is_zero(n: &i32) -> bool {
    *n == 0
}
fn is_one(n: &i32) -> bool {
    *n == 1
}
fn one() -> i32 {
    1
}
fn align_start() -> Align {
    Align::Start
}
fn align_center() -> Align {
    Align::Center
}
fn fg() -> String {
    "fg".into()
}
fn accent() -> String {
    "accent".into()
}
fn muted() -> String {
    "muted".into()
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ColumnNode {
    pub children: Vec<Node>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub padding: i32,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub gap: i32,
    #[serde(default = "align_start")]
    pub align: Align,
    #[serde(default = "align_start")]
    pub arrange: Align,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bg: Option<String>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub radius: i32,
    #[serde(default, rename = "padTop", skip_serializing_if = "Option::is_none")]
    pub pad_top: Option<i32>,
    #[serde(default, rename = "padBottom", skip_serializing_if = "Option::is_none")]
    pub pad_bottom: Option<i32>,
    #[serde(default, rename = "padStart", skip_serializing_if = "Option::is_none")]
    pub pad_start: Option<i32>,
    #[serde(default, rename = "padEnd", skip_serializing_if = "Option::is_none")]
    pub pad_end: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gradient: Option<Gradient>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub border: Option<String>,
    #[serde(default = "one", rename = "borderWidth", skip_serializing_if = "is_one")]
    pub border_width: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub pill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tap: Option<TapAction>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct RowNode {
    pub children: Vec<Node>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub padding: i32,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub gap: i32,
    #[serde(default = "align_center")]
    pub align: Align,
    #[serde(default = "align_start")]
    pub arrange: Align,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bg: Option<String>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub radius: i32,
    #[serde(default, rename = "padTop", skip_serializing_if = "Option::is_none")]
    pub pad_top: Option<i32>,
    #[serde(default, rename = "padBottom", skip_serializing_if = "Option::is_none")]
    pub pad_bottom: Option<i32>,
    #[serde(default, rename = "padStart", skip_serializing_if = "Option::is_none")]
    pub pad_start: Option<i32>,
    #[serde(default, rename = "padEnd", skip_serializing_if = "Option::is_none")]
    pub pad_end: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gradient: Option<Gradient>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub border: Option<String>,
    #[serde(default = "one", rename = "borderWidth", skip_serializing_if = "is_one")]
    pub border_width: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub pill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tap: Option<TapAction>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct StackNode {
    pub children: Vec<Node>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub padding: i32,
    #[serde(default)]
    pub align: StackAlign,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bg: Option<String>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub radius: i32,
    #[serde(default, rename = "padTop", skip_serializing_if = "Option::is_none")]
    pub pad_top: Option<i32>,
    #[serde(default, rename = "padBottom", skip_serializing_if = "Option::is_none")]
    pub pad_bottom: Option<i32>,
    #[serde(default, rename = "padStart", skip_serializing_if = "Option::is_none")]
    pub pad_start: Option<i32>,
    #[serde(default, rename = "padEnd", skip_serializing_if = "Option::is_none")]
    pub pad_end: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub gradient: Option<Gradient>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub border: Option<String>,
    #[serde(default = "one", rename = "borderWidth", skip_serializing_if = "is_one")]
    pub border_width: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub pill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tap: Option<TapAction>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct SpacerNode {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<i32>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

fn two() -> i32 {
    2
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct TextNode {
    pub value: String,
    #[serde(default)]
    pub style: TextStyleToken,
    #[serde(default = "fg")]
    pub color: String,
    #[serde(default = "align_start")]
    pub align: Align,
    #[serde(default = "two", rename = "maxLines")]
    pub max_lines: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub font: Option<FontToken>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub weight: Option<FontWeightToken>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub size: Option<i32>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub strike: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

fn i24() -> i32 {
    24
}
fn i48() -> i32 {
    48
}
fn i6() -> i32 {
    6
}
fn i8_() -> i32 {
    8
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct IconNode {
    pub name: String,
    #[serde(default = "i24")]
    pub size: i32,
    #[serde(default = "fg")]
    pub color: String,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ProgressNode {
    pub value: String,
    #[serde(default)]
    pub kind: ProgressKind,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default = "muted")]
    pub track: String,
    #[serde(default = "i48")]
    pub size: i32,
    #[serde(default = "i6")]
    pub thickness: i32,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub segments: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ShapeNode {
    #[serde(default)]
    pub shape: ShapeKind,
    #[serde(default = "i8_")]
    pub size: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub radius: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

fn i64_() -> i32 {
    64
}
fn i3() -> i32 {
    3
}
fn i2() -> i32 {
    2
}
fn i1() -> i32 {
    1
}
fn i96() -> i32 {
    96
}
fn dim() -> String {
    "muted".into()
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ChartNode {
    #[serde(default)]
    pub kind: ChartKind,
    pub values: Vec<f64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub max: Option<f64>,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default = "dim")]
    pub dim: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub track: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub highlight: Option<i32>,
    #[serde(default = "i64_")]
    pub height: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default = "i3")]
    pub gap: i32,
    #[serde(default = "i2")]
    pub radius: i32,
    #[serde(default = "i2")]
    pub thickness: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GridNode {
    pub rows: i32,
    pub cols: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub values: Option<Vec<f64>>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub progress: Option<String>,
    #[serde(default = "i6")]
    pub cell: i32,
    #[serde(default = "i3")]
    pub gap: i32,
    #[serde(default)]
    pub shape: CellShape,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default = "muted")]
    pub track: String,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct DotMatrixNode {
    pub value: String,
    #[serde(default = "i3")]
    pub dot: i32,
    #[serde(default = "i1")]
    pub gap: i32,
    #[serde(default)]
    pub shape: CellShape,
    #[serde(default = "fg")]
    pub color: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub off: Option<String>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ClockNode {
    #[serde(default = "i96")]
    pub size: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub face: Option<String>,
    #[serde(default = "fg")]
    pub hands: String,
    #[serde(default = "accent")]
    pub accent: String,
    #[serde(default)]
    pub ticks: TickKind,
    #[serde(default = "muted", rename = "tickColor")]
    pub tick_color: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub zone: Option<String>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum GameKind {
    Snake,
    Shooter,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameNode {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub kind: Option<GameKind>,
    /// v3: the whole game as data.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub rules: Option<GameRules>,
    #[serde(default = "i12")]
    pub cols: i32,
    #[serde(default = "i8_")]
    pub rows: i32,
    #[serde(default = "i6")]
    pub cell: i32,
    #[serde(default = "i2")]
    pub gap: i32,
    #[serde(default)]
    pub shape: CellShape,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default = "fg")]
    pub target: String,
    #[serde(default = "muted")]
    pub track: String,
    #[serde(default = "i5")]
    pub speed: i32,
    #[serde(default = "yes")]
    pub controls: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

fn i12() -> i32 {
    12
}
fn i5() -> i32 {
    5
}
fn yes() -> bool {
    true
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct ImageNode {
    pub src: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub width: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default)]
    pub fit: ImageFit,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub radius: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub pill: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub scrim: Option<String>,
    #[serde(default, skip_serializing_if = "is_zero")]
    pub blur: i32,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

/// Shared view of column/row/stack.
pub struct Container<'a> {
    pub children: &'a [Node],
    pub padding: i32,
    pub bg: Option<&'a str>,
    pub radius: i32,
    pub pads: [(&'static str, Option<i32>); 4],
    pub gradient: Option<&'a Gradient>,
    pub border: Option<&'a str>,
    pub border_width: i32,
    pub pill: bool,
    pub width: Option<i32>,
    pub height: Option<i32>,
    pub tap: Option<&'a TapAction>,
}

macro_rules! container_of {
    ($n:expr) => {
        Container {
            children: &$n.children,
            padding: $n.padding,
            bg: $n.bg.as_deref(),
            radius: $n.radius,
            pads: [("padTop", $n.pad_top), ("padBottom", $n.pad_bottom), ("padStart", $n.pad_start), ("padEnd", $n.pad_end)],
            gradient: $n.gradient.as_ref(),
            border: $n.border.as_deref(),
            border_width: $n.border_width,
            pill: $n.pill,
            width: $n.width,
            height: $n.height,
            tap: $n.tap.as_ref(),
        }
    };
}

impl Node {
    pub fn container(&self) -> Option<Container<'_>> {
        match self {
            Node::Column(n) => Some(container_of!(n)),
            Node::Row(n) => Some(container_of!(n)),
            Node::Stack(n) => Some(container_of!(n)),
            _ => None,
        }
    }

    pub fn children_mut(&mut self) -> Option<&mut Vec<Node>> {
        match self {
            Node::Column(n) => Some(&mut n.children),
            Node::Row(n) => Some(&mut n.children),
            Node::Stack(n) => Some(&mut n.children),
            _ => None,
        }
    }

    /// Depth-first walk, root depth 1.
    pub fn walk<'a>(&'a self, depth: usize, f: &mut dyn FnMut(&'a Node, usize)) {
        f(self, depth);
        if let Some(c) = self.container() {
            for child in c.children {
                child.walk(depth + 1, f);
            }
        }
    }
}

/// The v1 icon set.
pub const ICON_NAMES: [&str; 16] = [
    "sun", "moon", "cloud", "rain", "snow", "bolt", "drop", "battery", "heart", "star", "sparkle", "check", "clock",
    "calendar", "pin", "music",
];

/// Icons added in v2.
pub const ICON_NAMES_V2: [&str; 16] = [
    "play", "pause", "plus", "arrow_up", "arrow_down", "arrow_right", "circle", "check_circle", "flame", "mail", "wifi",
    "bell", "home", "lock", "person", "bed",
];

// ---------------------------------------------------------------------------------------------
// v3: tap actions, html nodes and game rules. Same names and defaults as DotSpec.kt.

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum TapKind {
    #[default]
    Open,
    Sheet,
    App,
    None,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct SheetRow {
    pub label: String,
    pub value: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Default)]
#[serde(deny_unknown_fields)]
pub struct TapAction {
    #[serde(default, rename = "do")]
    pub kind: TapKind,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub text: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub rows: Vec<SheetRow>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub android: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub ios: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct HtmlNode {
    pub html: String,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub css: String,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub js: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub height: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub label: Option<String>,
    #[serde(default, skip_serializing_if = "is_false")]
    pub grow: bool,
    #[serde(default, skip_serializing_if = "is_false")]
    pub fill: bool,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum GameDir {
    Up,
    Down,
    Left,
    #[default]
    Right,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum GameControl {
    #[default]
    Steer,
    Step,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum GameAxis {
    #[default]
    Both,
    X,
    Y,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum GameEdge {
    Remove,
    Wrap,
    Bounce,
    Stop,
    Lose,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq, Default)]
#[serde(rename_all = "lowercase")]
pub enum SpawnAt {
    #[default]
    Random,
    Top,
    Bottom,
    Left,
    Right,
    Cells,
    Area,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum HitAction {
    RemoveA,
    RemoveB,
    Score,
    Grow,
    Life,
    Lose,
    Win,
    BounceA,
    BounceB,
    Reset,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "lowercase")]
pub enum GameValue {
    Score,
    Tick,
    Lives,
    Length,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameMotion {
    #[serde(default)]
    pub dx: i32,
    #[serde(default)]
    pub dy: i32,
    #[serde(default = "one")]
    pub every: i32,
}

fn edge_remove() -> GameEdge {
    GameEdge::Remove
}
fn edge_stop() -> GameEdge {
    GameEdge::Stop
}
fn full() -> f64 {
    1.0
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameThing {
    pub id: String,
    #[serde(default = "accent")]
    pub color: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub shape: Option<CellShape>,
    #[serde(default = "full")]
    pub opacity: f64,
    #[serde(default, rename = "move", skip_serializing_if = "Option::is_none")]
    pub motion: Option<GameMotion>,
    #[serde(default = "edge_remove")]
    pub edge: GameEdge,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameTail {
    pub thing: String,
    #[serde(default = "i2")]
    pub length: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameBody {
    pub thing: String,
    pub cells: Vec<Vec<i32>>,
}


#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameFire {
    pub thing: String,
    #[serde(default = "i3")]
    pub max: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GamePlayer {
    pub thing: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub x: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub y: Option<i32>,
    #[serde(default)]
    pub control: GameControl,
    #[serde(default)]
    pub dir: GameDir,
    #[serde(default = "one")]
    pub every: i32,
    #[serde(default)]
    pub axis: GameAxis,
    #[serde(default = "edge_stop")]
    pub edge: GameEdge,
    #[serde(default, skip_serializing_if = "is_false")]
    pub reverse: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tail: Option<GameTail>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub body: Option<GameBody>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub fire: Option<GameFire>,
    #[serde(default)]
    pub fall: i32,
    #[serde(default = "one")]
    pub jump: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameArea {
    #[serde(default)]
    pub x: i32,
    #[serde(default)]
    pub y: i32,
    pub w: i32,
    pub h: i32,
}

fn max_entities() -> i32 {
    crate::validate::limits::GAME_MAX_ENTITIES
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameSpawn {
    pub thing: String,
    #[serde(default)]
    pub at: SpawnAt,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub start: Option<i32>,
    #[serde(default)]
    pub every: i32,
    #[serde(default)]
    pub keep: i32,
    #[serde(default = "max_entities")]
    pub max: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cells: Option<Vec<Vec<i32>>>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub area: Option<GameArea>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameHit {
    pub a: String,
    pub b: String,
    #[serde(rename = "do")]
    pub actions: Vec<HitAction>,
    #[serde(default = "one")]
    pub points: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameWhen {
    pub value: GameValue,
    pub at: i32,
    #[serde(default, rename = "do")]
    pub actions: Vec<HitAction>,
    #[serde(default = "one")]
    pub points: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub speed: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub spawn: Option<i32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub every: Option<i32>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(deny_unknown_fields)]
pub struct GameRules {
    pub things: Vec<GameThing>,
    pub player: GamePlayer,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub spawn: Vec<GameSpawn>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub hits: Vec<GameHit>,
    #[serde(default = "one")]
    pub lives: i32,
    #[serde(default)]
    pub goal: i32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub clear: Option<String>,
    #[serde(default, rename = "scoreEvery")]
    pub score_every: i32,
    #[serde(default)]
    pub faster: i32,
    #[serde(default, rename = "when", skip_serializing_if = "Vec::is_empty")]
    pub when_rules: Vec<GameWhen>,
}
