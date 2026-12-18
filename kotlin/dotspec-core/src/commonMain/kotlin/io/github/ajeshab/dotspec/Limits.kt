package io.github.ajeshab.dotspec

/** Hard limits of DotSpec v1. Shared by the validator, the auto-fixer and the schema annotations. */
object Limits {
    const val VERSION = 1

    const val MAX_DEPTH = 6
    const val MAX_NODES = 30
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

    /** Minimum WCAG contrast between theme fg and bg before the validator warns. */
    const val MIN_CONTRAST = 3.0

    const val HEX_COLOR = "^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"
    const val COLOR_REF = "^(#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?|bg|fg|accent|muted)$"
    const val ISO_DATE = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$"
    const val DATA_KEY = "^[a-z][a-z0-9_]{0,15}$"
    const val ICON_REF = "^([a-z_]+|\\{\\{ *[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]* *\\}\\})$"
    const val PROGRESS_VALUE = "^(0(\\.[0-9]+)?|1(\\.0+)?|\\{\\{ *[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]* *\\}\\})$"
}
