package io.github.ajeshab.dotspec

/** Hard limits of DotSpec. Shared by the validator, the auto-fixer and the schema annotations. */
object Limits {
    /** The newest version. Every earlier version is still accepted. */
    const val VERSION = 3
    const val V2 = 2
    const val V3 = 3
    const val V1 = 1

    const val MAX_DEPTH = 6
    const val MAX_NODES = 30
    /** v2 allows more nodes, since charts and grids are single nodes but cost more to draw. */
    const val MAX_NODES_V2 = 40
    /** Glance (RemoteViews) allows at most 10 children in a Row or Column. */
    const val MAX_CHILDREN = 10
    const val MAX_DATA_SOURCES = 4

    const val PADDING_MAX = 32
    const val GAP_MAX = 24
    const val RADIUS_MAX = 32
    const val SPACER_MAX = 48

    const val TEXT_MAX_LEN = 120
    const val LABEL_MAX_LEN = 40
    const val MAX_LINES_MIN = 1
    const val MAX_LINES_MAX = 4

    const val ICON_MIN = 12
    const val ICON_MAX = 64

    const val RING_MIN = 16
    const val RING_MAX = 160
    const val THICKNESS_MIN = 2
    const val THICKNESS_MAX = 16

    const val SHAPE_SIZE_MIN = 1
    const val SHAPE_SIZE_MAX = 64
    const val RECT_MIN = 1
    const val RECT_MAX = 320

    // v2
    const val GRADIENT_MAX_COLORS = 3
    const val BORDER_MIN = 1
    const val BORDER_MAX = 4
    const val BOX_MIN = 1
    const val BOX_MAX = 360
    const val TEXT_SIZE_MIN = 8
    const val TEXT_SIZE_MAX = 120
    const val SEGMENTS_MAX = 60
    const val CHART_MIN_VALUES = 2
    const val CHART_MAX_VALUES = 32
    const val CHART_VALUE_MAX = 1_000_000.0
    const val CHART_SIZE_MIN = 16
    const val CHART_SIZE_MAX = 240
    const val CHART_GAP_MAX = 12
    const val CHART_RADIUS_MAX = 16
    const val LINE_MIN = 1
    const val LINE_MAX = 8
    const val GRID_ROWS_MAX = 16
    const val GRID_COLS_MAX = 32
    const val GRID_MAX_CELLS = 400
    const val CELL_MIN = 2
    const val CELL_MAX = 32
    const val CELL_GAP_MAX = 12
    const val DOTMATRIX_MAX_LEN = 48
    const val DOT_MIN = 1
    const val DOT_MAX = 12
    const val DOT_GAP_MAX = 6
    const val CLOCK_MIN = 32
    const val CLOCK_MAX = 240
    const val BLUR_MAX = 24
    const val GAME_COLS_MIN = 6
    const val GAME_COLS_MAX = 24
    const val GAME_ROWS_MIN = 5
    const val GAME_ROWS_MAX = 16
    const val GAME_SPEED_MIN = 1
    const val GAME_SPEED_MAX = 10
    const val MAX_GAMES = 1

    // v3 html nodes: run in the host app only, in an offline sandbox.
    const val HTML_MAX = 16_000
    const val CSS_MAX = 8_000
    const val JS_MAX = 16_000
    const val MAX_HTML = 1
    /** Height of a game node's score and button row. */
    const val GAME_CONTROLS_HEIGHT = 28

    // v3 game rules
    const val GAME_MAX_THINGS = 8
    const val GAME_MAX_SPAWNS = 8
    const val GAME_MAX_HITS = 16
    const val GAME_ACTIONS_MAX = 6
    const val GAME_EVERY_MAX = 10
    const val GAME_JUMP_MAX = 4
    const val GAME_TAIL_MAX = 32
    const val GAME_BODY_MAX = 8
    const val GAME_BODY_REACH = 2
    const val GAME_FIRE_MAX = 8
    const val GAME_SPAWN_START_MAX = 64
    const val GAME_SPAWN_EVERY_MAX = 100
    const val GAME_KEEP_MAX = 16
    const val GAME_SPAWN_CELLS_MAX = 64
    const val GAME_POINTS_MAX = 100
    const val GAME_LIVES_MAX = 9
    const val GAME_GOAL_MAX = 999
    /** Things on the board at once (the player and its tail and body not counted). */
    const val GAME_MAX_ENTITIES = 120
    const val GAME_MAX_WHEN = 8
    const val SHEET_TITLE_MAX = 40
    const val SHEET_LABEL_MAX = 40
    const val SHEET_MAX_ROWS = 6
    const val ANDROID_PACKAGE = "^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$"
    const val IOS_SCHEME = "^[a-zA-Z][a-zA-Z0-9+.-]{0,31}$"
    const val GAME_WHEN_AT_MAX = 9999
    const val GAME_OPACITY_MIN = 0.1
    /** Hit targets that mean the edge of the board, not a thing. */
    val GAME_EDGES = listOf("top", "bottom", "left", "right")

    fun maxNodes(v: Int) = if (v >= 2) MAX_NODES_V2 else MAX_NODES

    /** Minimum WCAG contrast between theme fg and bg before the validator warns. */
    const val MIN_CONTRAST = 3.0

    const val HEX_COLOR = "^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"
    const val COLOR_REF = "^(#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?|bg|fg|accent|muted)$"
    const val ISO_DATE = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$"
    const val DATA_KEY = "^[a-z][a-z0-9_]{0,15}$"
    const val ICON_REF = "^([a-z_]+|\\{\\{ *[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]* *\\}\\})$"
    const val PROGRESS_VALUE = "^(0(\\.[0-9]+)?|1(\\.0+)?|\\{\\{ *[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]* *\\}\\})$"
}
