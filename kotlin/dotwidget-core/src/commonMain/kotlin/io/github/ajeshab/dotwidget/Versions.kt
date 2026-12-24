package io.github.ajeshab.dotwidget

/**
 * Which DotWidget version a spec needs. A spec that uses any v2 field, node type or icon must say
 * "v": 2, so a renderer that only knows v1 rejects it instead of drawing it wrong.
 */
object Versions {
    /** One use of a v2 feature: where it is and what it is. */
    data class Feature(val path: String, val what: String)

    /** Every v2 feature the spec uses, in tree order. Empty means v1 is enough. */
    fun v2Features(spec: DotWidgetSpec): List<Feature> {
        val out = mutableListOf<Feature>()
        fun visit(node: Node, path: String) {
            fun f(field: String, what: String = field) { out += Feature("$path.$field", what) }
            when (node) {
                is ChartNode -> out += Feature(path, "chart nodes")
                is GridNode -> out += Feature(path, "grid nodes")
                is DotMatrixNode -> out += Feature(path, "dotmatrix nodes")
                is ClockNode -> out += Feature(path, "clock nodes")
                is ImageNode -> out += Feature(path, "image nodes")
                is TextNode -> {
                    if (node.weight != null) f("weight")
                    if (node.size != null) f("size")
                    if (node.strike) f("strike")
                }
                is IconNode -> if (Templates.singleBinding(node.name) == null && node.name in Icons.v2) f("name", "the icon \"${node.name}\"")
                is ProgressNode -> {
                    if (node.kind == ProgressKind.ARC) f("kind", "arc progress")
                    if (node.segments != 0) f("segments")
                }
                else -> Unit
            }
            if (node is ContainerNode) {
                if (node.padTop != null) f("padTop")
                if (node.padBottom != null) f("padBottom")
                if (node.padStart != null) f("padStart")
                if (node.padEnd != null) f("padEnd")
                if (node.gradient != null) f("gradient")
                if (node.border != null) f("border")
                if (node.borderWidth != 1) f("borderWidth")
                if (node.pill) f("pill")
                if (node.width != null) f("width")
                if (node.height != null) f("height")
                node.children.forEachIndexed { i, c -> visit(c, "$path.children[$i]") }
            }
        }
        if (spec.theme.pill) out += Feature("$.theme.pill", "pill")
        visit(spec.root, "$.root")
        return out
    }

    /** Every v3 feature the spec uses, in tree order. */
    fun v3Features(spec: DotWidgetSpec): List<Feature> {
        val out = mutableListOf<Feature>()
        fun visit(node: Node, path: String) {
            if (node is GridNode && node.colors != null) out += Feature("$path.colors", "grid palettes")
            if (node is ContainerNode && node.tap != null) out += Feature("$path.tap", "tap actions")
            if (node is ContainerNode) node.children.forEachIndexed { i, c -> visit(c, "$path.children[$i]") }
        }
        if (spec.tap != null) out += Feature("$.tap", "tap actions")
        visit(spec.root, "$.root")
        return out
    }

    /** The lowest version that can describe this spec. */
    fun required(spec: DotWidgetSpec): Int {
        if (v3Features(spec).isNotEmpty()) return 3
        if (v2Features(spec).isNotEmpty()) return 2
        var count = 0
        var depth = 0
        spec.root.walk { _, d -> count++; if (d > depth) depth = d }
        return when {
            count > Limits.MAX_NODES_V2 || depth > Limits.MAX_DEPTH -> 3
            count > Limits.MAX_NODES -> 2
            else -> 1
        }
    }
}
