package io.github.ajeshab.dotspec

/**
 * Repairs small, unambiguous problems (out-of-range numbers, over-long text, too many children)
 * so a nearly-right AI answer does not cost a retry. Anything it cannot fix safely is left for
 * the validator to report.
 */
object DotSpecAutoFix {
    data class Result(val spec: DotSpec, val fixes: List<String>)

    fun fix(spec: DotSpec): Result {
        val fixes = mutableListOf<String>()
        fun clamp(path: String, v: Int, min: Int, max: Int): Int {
            val c = v.coerceIn(min, max)
            if (c != v) fixes += "$path clamped $v -> $c"
            return c
        }
        fun clampN(path: String, v: Int?, min: Int, max: Int): Int? = v?.let { clamp(path, it, min, max) }
        fun text(path: String, s: String, max: Int): String {
            if (s.length <= max) return s
            fixes += "$path truncated to $max characters"
            return s.take(max)
        }
        fun angle(path: String, v: Int): Int {
            val a = ((v % 360) + 360) % 360
            if (a != v) fixes += "$path wrapped $v -> $a"
            return a
        }
        fun kids(path: String, list: List<Node>): List<Node> {
            if (list.size <= Limits.MAX_CHILDREN) return list
            fixes += "$path dropped ${list.size - Limits.MAX_CHILDREN} extra children"
            return list.take(Limits.MAX_CHILDREN)
        }

        fun fixNode(n: Node, p: String): Node = when (n) {
            is ColumnNode -> n.copy(
                children = kids("$p.children", n.children).mapIndexed { i, c -> fixNode(c, "$p.children[$i]") },
                padding = clamp("$p.padding", n.padding, 0, Limits.PADDING_MAX),
                gap = clamp("$p.gap", n.gap, 0, Limits.GAP_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            ).let { c -> c.copy(
                padTop = clampN("$p.padTop", c.padTop, 0, Limits.PADDING_MAX),
                padBottom = clampN("$p.padBottom", c.padBottom, 0, Limits.PADDING_MAX),
                padStart = clampN("$p.padStart", c.padStart, 0, Limits.PADDING_MAX),
                padEnd = clampN("$p.padEnd", c.padEnd, 0, Limits.PADDING_MAX),
                gradient = c.gradient?.let { g -> g.copy(angle = angle("$p.gradient.angle", g.angle)) },
                borderWidth = clamp("$p.borderWidth", c.borderWidth, Limits.BORDER_MIN, Limits.BORDER_MAX),
                width = clampN("$p.width", c.width, Limits.BOX_MIN, Limits.BOX_MAX),
                height = clampN("$p.height", c.height, Limits.BOX_MIN, Limits.BOX_MAX),
            ) }
            is RowNode -> n.copy(
                children = kids("$p.children", n.children).mapIndexed { i, c -> fixNode(c, "$p.children[$i]") },
                padding = clamp("$p.padding", n.padding, 0, Limits.PADDING_MAX),
                gap = clamp("$p.gap", n.gap, 0, Limits.GAP_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            ).let { c -> c.copy(
                padTop = clampN("$p.padTop", c.padTop, 0, Limits.PADDING_MAX),
                padBottom = clampN("$p.padBottom", c.padBottom, 0, Limits.PADDING_MAX),
                padStart = clampN("$p.padStart", c.padStart, 0, Limits.PADDING_MAX),
                padEnd = clampN("$p.padEnd", c.padEnd, 0, Limits.PADDING_MAX),
                gradient = c.gradient?.let { g -> g.copy(angle = angle("$p.gradient.angle", g.angle)) },
                borderWidth = clamp("$p.borderWidth", c.borderWidth, Limits.BORDER_MIN, Limits.BORDER_MAX),
                width = clampN("$p.width", c.width, Limits.BOX_MIN, Limits.BOX_MAX),
                height = clampN("$p.height", c.height, Limits.BOX_MIN, Limits.BOX_MAX),
            ) }
            is StackNode -> n.copy(
                children = kids("$p.children", n.children).mapIndexed { i, c -> fixNode(c, "$p.children[$i]") },
                padding = clamp("$p.padding", n.padding, 0, Limits.PADDING_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            ).let { c -> c.copy(
                padTop = clampN("$p.padTop", c.padTop, 0, Limits.PADDING_MAX),
                padBottom = clampN("$p.padBottom", c.padBottom, 0, Limits.PADDING_MAX),
                padStart = clampN("$p.padStart", c.padStart, 0, Limits.PADDING_MAX),
                padEnd = clampN("$p.padEnd", c.padEnd, 0, Limits.PADDING_MAX),
                gradient = c.gradient?.let { g -> g.copy(angle = angle("$p.gradient.angle", g.angle)) },
                borderWidth = clamp("$p.borderWidth", c.borderWidth, Limits.BORDER_MIN, Limits.BORDER_MAX),
                width = clampN("$p.width", c.width, Limits.BOX_MIN, Limits.BOX_MAX),
                height = clampN("$p.height", c.height, Limits.BOX_MIN, Limits.BOX_MAX),
            ) }
            is SpacerNode -> n.copy(size = clampN("$p.size", n.size, 0, Limits.SPACER_MAX))
            is TextNode -> n.copy(
                value = text("$p.value", n.value, Limits.TEXT_MAX_LEN),
                maxLines = clamp("$p.maxLines", n.maxLines, Limits.MAX_LINES_MIN, Limits.MAX_LINES_MAX),
                size = clampN("$p.size", n.size, Limits.TEXT_SIZE_MIN, Limits.TEXT_SIZE_MAX),
            )
            is IconNode -> n.copy(size = clamp("$p.size", n.size, Limits.ICON_MIN, Limits.ICON_MAX))
            is ProgressNode -> {
                val literal = n.value.trim().toDoubleOrNull()
                val value = if (literal != null && (literal < 0 || literal > 1)) {
                    val c = literal.coerceIn(0.0, 1.0)
                    fixes += "$p.value clamped $literal -> $c"
                    c.toString()
                } else n.value
                n.copy(
                    value = value,
                    size = clamp("$p.size", n.size, Limits.RING_MIN, Limits.RING_MAX),
                    thickness = clamp("$p.thickness", n.thickness, Limits.THICKNESS_MIN, Limits.THICKNESS_MAX),
                    segments = clamp("$p.segments", n.segments, 0, Limits.SEGMENTS_MAX),
                )
            }
            is ShapeNode -> n.copy(
                size = clamp("$p.size", n.size, Limits.SHAPE_SIZE_MIN, Limits.SHAPE_SIZE_MAX),
                width = clampN("$p.width", n.width, Limits.RECT_MIN, Limits.RECT_MAX),
                height = clampN("$p.height", n.height, Limits.RECT_MIN, Limits.RECT_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            )
            is ChartNode -> {
                var values = n.values
                if (values.size > Limits.CHART_MAX_VALUES) {
                    fixes += "$p.values dropped ${values.size - Limits.CHART_MAX_VALUES} extra values"
                    values = values.take(Limits.CHART_MAX_VALUES)
                }
                if (values.any { it.isFinite() && it < 0.0 }) {
                    fixes += "$p.values negative values set to 0"
                    values = values.map { if (it.isFinite() && it < 0.0) 0.0 else it }
                }
                n.copy(
                    values = values,
                    highlight = n.highlight?.takeIf { it in values.indices }.also { if (it == null && n.highlight != null) fixes += "$p.highlight removed (no such value)" },
                    height = clamp("$p.height", n.height, Limits.CHART_SIZE_MIN, Limits.CHART_SIZE_MAX),
                    width = clampN("$p.width", n.width, Limits.CHART_SIZE_MIN, Limits.BOX_MAX),
                    gap = clamp("$p.gap", n.gap, 0, Limits.CHART_GAP_MAX),
                    radius = clamp("$p.radius", n.radius, 0, Limits.CHART_RADIUS_MAX),
                    thickness = clamp("$p.thickness", n.thickness, Limits.LINE_MIN, Limits.LINE_MAX),
                )
            }
            is GridNode -> {
                val rows = clamp("$p.rows", n.rows, 1, Limits.GRID_ROWS_MAX)
                val cols = clamp("$p.cols", n.cols, 1, Limits.GRID_COLS_MAX)
                val cells = rows * cols
                var values = n.values
                if (values != null && values.size > cells) {
                    fixes += "$p.values dropped ${values.size - cells} extra values"
                    values = values.take(cells)
                }
                if (values != null && values.any { it.isFinite() && (it < 0.0 || it > 1.0) }) {
                    fixes += "$p.values clamped to 0..1"
                    values = values.map { if (it.isFinite()) it.coerceIn(0.0, 1.0) else it }
                }
                n.copy(
                    rows = rows,
                    cols = cols,
                    values = values,
                    cell = clamp("$p.cell", n.cell, Limits.CELL_MIN, Limits.CELL_MAX),
                    gap = clamp("$p.gap", n.gap, 0, Limits.CELL_GAP_MAX),
                )
            }
            is DotMatrixNode -> n.copy(
                value = text("$p.value", n.value, Limits.DOTMATRIX_MAX_LEN),
                dot = clamp("$p.dot", n.dot, Limits.DOT_MIN, Limits.DOT_MAX),
                gap = clamp("$p.gap", n.gap, 0, Limits.DOT_GAP_MAX),
            )
            is ClockNode -> n.copy(size = clamp("$p.size", n.size, Limits.CLOCK_MIN, Limits.CLOCK_MAX))
            is GameNode -> n.copy(
                cols = clamp("$p.cols", n.cols, Limits.GAME_COLS_MIN, Limits.GAME_COLS_MAX),
                rows = clamp("$p.rows", n.rows, Limits.GAME_ROWS_MIN, Limits.GAME_ROWS_MAX),
                cell = clamp("$p.cell", n.cell, Limits.CELL_MIN, Limits.CELL_MAX),
                gap = clamp("$p.gap", n.gap, 0, Limits.CELL_GAP_MAX),
                speed = clamp("$p.speed", n.speed, Limits.GAME_SPEED_MIN, Limits.GAME_SPEED_MAX),
            )
            is HtmlNode -> n.copy(
                height = clampN("$p.height", n.height, Limits.BOX_MIN, Limits.BOX_MAX),
                label = n.label?.let { text("$p.label", it, Limits.LABEL_MAX_LEN) },
            )
            is ImageNode -> n.copy(
                width = clampN("$p.width", n.width, Limits.BOX_MIN, Limits.BOX_MAX),
                height = clampN("$p.height", n.height, Limits.BOX_MIN, Limits.BOX_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
                blur = clamp("$p.blur", n.blur, 0, Limits.BLUR_MAX),
            )
        }

        val body = spec.copy(
            theme = spec.theme.copy(radius = clamp("$.theme.radius", spec.theme.radius, 0, Limits.RADIUS_MAX)),
            root = fixNode(spec.root, "$.root"),
        )
        // An unknown version becomes the lowest one that covers the spec; a v1 spec that uses
        // v2 features is moved up to v2.
        val needed = Versions.required(body)
        val v = when {
            spec.v < Limits.V1 || spec.v > Limits.VERSION -> needed
            spec.v < needed -> needed
            else -> spec.v
        }
        if (v != spec.v) fixes += "$.v set to $v"
        return Result(body.copy(v = v), fixes)
    }
}
