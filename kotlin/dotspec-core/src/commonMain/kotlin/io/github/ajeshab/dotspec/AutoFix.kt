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
            )
            is RowNode -> n.copy(
                children = kids("$p.children", n.children).mapIndexed { i, c -> fixNode(c, "$p.children[$i]") },
                padding = clamp("$p.padding", n.padding, 0, Limits.PADDING_MAX),
                gap = clamp("$p.gap", n.gap, 0, Limits.GAP_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            )
            is StackNode -> n.copy(
                children = kids("$p.children", n.children).mapIndexed { i, c -> fixNode(c, "$p.children[$i]") },
                padding = clamp("$p.padding", n.padding, 0, Limits.PADDING_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            )
            is SpacerNode -> n.copy(size = clampN("$p.size", n.size, 0, Limits.SPACER_MAX))
            is TextNode -> n.copy(
                value = text("$p.value", n.value, Limits.TEXT_MAX_LEN),
                maxLines = clamp("$p.maxLines", n.maxLines, Limits.MAX_LINES_MIN, Limits.MAX_LINES_MAX),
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
                )
            }
            is ShapeNode -> n.copy(
                size = clamp("$p.size", n.size, Limits.SHAPE_SIZE_MIN, Limits.SHAPE_SIZE_MAX),
                width = clampN("$p.width", n.width, Limits.RECT_MIN, Limits.RECT_MAX),
                height = clampN("$p.height", n.height, Limits.RECT_MIN, Limits.RECT_MAX),
                radius = clamp("$p.radius", n.radius, 0, Limits.RADIUS_MAX),
            )
        }

        val fixed = spec.copy(
            v = Limits.VERSION,
            theme = spec.theme.copy(radius = clamp("$.theme.radius", spec.theme.radius, 0, Limits.RADIUS_MAX)),
            root = fixNode(spec.root, "$.root"),
        )
        if (spec.v != Limits.VERSION) fixes += "$.v set to ${Limits.VERSION}"
        return Result(fixed, fixes)
    }
}
