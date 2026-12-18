package io.github.ajeshab.dotspec

import kotlinx.datetime.TimeZone

enum class Severity { ERROR, WARNING }

data class Issue(val path: String, val code: String, val message: String, val severity: Severity = Severity.ERROR) {
    override fun toString() = "${severity.name.lowercase()} $path [$code] $message"
}

data class ValidationResult(val issues: List<Issue>) {
    val errors get() = issues.filter { it.severity == Severity.ERROR }
    val warnings get() = issues.filter { it.severity == Severity.WARNING }
    val isValid get() = errors.isEmpty()
}

/**
 * The DotSpec validator. Run it before saving, rendering or serving a spec. Its messages are
 * written to be read by people and can be fed back to a model that generated the spec.
 */
object DotSpecValidator {
    private val reservedKeys = Bindings.globals.keys
    private val dataKey = Regex(Limits.DATA_KEY)
    private val urlLike = Regex(
        """(?i)(://|www\.|\b[a-z0-9-]+\.(com|net|org|in|io|app|xyz|me|co|ly|link|gg|tv)\b)""",
    )
    private val controlChars = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

    fun validate(json: String): ValidationResult = when (val r = DotSpecJson.parse(json)) {
        is DotSpecJson.ParseResult.Ok -> validate(r.spec)
        is DotSpecJson.ParseResult.Error -> ValidationResult(listOf(Issue("$", "parse", r.message)))
    }

    fun validate(spec: DotSpec): ValidationResult {
        val issues = mutableListOf<Issue>()
        fun err(path: String, code: String, msg: String) { issues += Issue(path, code, msg) }
        fun warn(path: String, code: String, msg: String) { issues += Issue(path, code, msg, Severity.WARNING) }

        if (spec.v != Limits.VERSION) err("$.v", "version", "Only DotSpec v${Limits.VERSION} is supported.")

        // Theme
        val t = spec.theme
        listOf("bg" to t.bg, "fg" to t.fg, "accent" to t.accent, "muted" to t.muted).forEach { (k, v) ->
            if (!Colors.isHex(v)) err("$.theme.$k", "color", "Theme colours must be hex like #1A1A1A or #1A1A1ACC.")
        }
        checkRange(issues, "$.theme.radius", t.radius, 0, Limits.RADIUS_MAX)
        if (Colors.isHex(t.bg) && Colors.isHex(t.fg)) {
            val c = Colors.contrast(Colors.parseHex(t.bg)!!, Colors.parseHex(t.fg)!!)
            if (c < Limits.MIN_CONTRAST) {
                warn("$.theme", "contrast", "fg on bg contrast is ${round1(c)}:1; aim for at least ${Limits.MIN_CONTRAST}:1.")
            }
        }

        // Data sources
        if (spec.data.size > Limits.MAX_DATA_SOURCES) {
            err("$.data", "data_count", "At most ${Limits.MAX_DATA_SOURCES} data sources.")
        }
        spec.data.forEach { (key, src) ->
            val p = "$.data.$key"
            if (!dataKey.matches(key)) err(p, "data_key", "Data keys are lowercase letters, digits and _, starting with a letter, up to 16 chars.")
            if (key in reservedKeys) err(p, "data_key", "\"$key\" is a built-in namespace; pick another key.")
            when (src) {
                is CountdownSource -> {
                    val to = BindingResolver.parseDate(src.to)
                    if (to == null) err("$p.to", "date", "Use a real date in YYYY-MM-DD form.")
                    if (src.from != null) {
                        val from = BindingResolver.parseDate(src.from)
                        if (from == null) err("$p.from", "date", "Use a real date in YYYY-MM-DD form.")
                        else if (to != null && from >= to) err("$p.from", "date_order", "from must be before to.")
                    }
                    src.label?.let { checkText(issues, "$p.label", it, Limits.LABEL_MAX_LEN) }
                }
                is ClockSource -> {
                    if (runCatching { TimeZone.of(src.tz) }.isFailure) err("$p.tz", "timezone", "Unknown time zone \"${src.tz}\". Use an IANA id like Asia/Dubai.")
                    src.label?.let { checkText(issues, "$p.label", it, 24) }
                }
            }
        }

        // Tree
        var count = 0
        var maxDepth = 0
        fun visit(node: Node, path: String, depth: Int) {
            count++
            if (depth > maxDepth) maxDepth = depth
            checkNode(spec, node, path, issues)
            if (node is ContainerNode) {
                node.children.forEachIndexed { i, child -> visit(child, "$path.children[$i]", depth + 1) }
            }
        }
        visit(spec.root, "$.root", 1)
        if (count > Limits.MAX_NODES) err("$.root", "node_count", "Too many nodes ($count); the limit is ${Limits.MAX_NODES}.")
        if (maxDepth > Limits.MAX_DEPTH) err("$.root", "depth", "Tree is $maxDepth levels deep; the limit is ${Limits.MAX_DEPTH}.")

        return ValidationResult(issues)
    }

    private fun checkNode(spec: DotSpec, node: Node, path: String, issues: MutableList<Issue>) {
        fun err(p: String, code: String, msg: String) { issues += Issue(p, code, msg) }
        fun color(p: String, v: String?) {
            if (v != null && !Colors.isRef(v)) err(p, "color", "Use a theme token (bg, fg, accent, muted) or hex like #FF4D2E.")
        }

        if (node is ContainerNode) {
            if (node.children.isEmpty()) err("$path.children", "empty", "A container needs at least one child.")
            if (node.children.size > Limits.MAX_CHILDREN) err("$path.children", "children", "At most ${Limits.MAX_CHILDREN} children per container.")
            checkRange(issues, "$path.padding", node.padding, 0, Limits.PADDING_MAX)
            checkRange(issues, "$path.radius", node.radius, 0, Limits.RADIUS_MAX)
            color("$path.bg", node.bg)
        }

        when (node) {
            is ColumnNode -> checkRange(issues, "$path.gap", node.gap, 0, Limits.GAP_MAX)
            is RowNode -> checkRange(issues, "$path.gap", node.gap, 0, Limits.GAP_MAX)
            is StackNode -> Unit
            is SpacerNode -> node.size?.let { checkRange(issues, "$path.size", it, 0, Limits.SPACER_MAX) }
            is TextNode -> {
                checkText(issues, "$path.value", node.value, Limits.TEXT_MAX_LEN)
                checkRange(issues, "$path.maxLines", node.maxLines, Limits.MAX_LINES_MIN, Limits.MAX_LINES_MAX)
                color("$path.color", node.color)
                checkTemplate(spec, "$path.value", node.value, issues)
            }
            is IconNode -> {
                checkRange(issues, "$path.size", node.size, Limits.ICON_MIN, Limits.ICON_MAX)
                color("$path.color", node.color)
                val binding = Templates.singleBinding(node.name)
                if (binding != null) {
                    val def = Bindings.lookup(spec, binding)
                    if (def == null || def.kind != BindingKind.ICON) err("$path.name", "binding", "$binding is not an icon binding; use {{weather.icon}} or a bundled icon name.")
                } else if (node.name !in Icons.names) {
                    err("$path.name", "icon", "Unknown icon \"${node.name}\". Bundled icons: ${Icons.names.sorted().joinToString()}.")
                }
            }
            is ProgressNode -> {
                checkRange(issues, "$path.size", node.size, Limits.RING_MIN, Limits.RING_MAX)
                checkRange(issues, "$path.thickness", node.thickness, Limits.THICKNESS_MIN, Limits.THICKNESS_MAX)
                color("$path.color", node.color)
                color("$path.track", node.track)
                val literal = node.value.trim().toDoubleOrNull()
                val binding = Templates.singleBinding(node.value)
                when {
                    literal != null -> if (literal < 0.0 || literal > 1.0) err("$path.value", "range", "Progress value must be between 0 and 1.")
                    binding != null -> {
                        val def = Bindings.lookup(spec, binding)
                        if (def == null || def.kind != BindingKind.NUMBER) {
                            err("$path.value", "binding", "$binding is not a numeric binding. Try {{battery.fraction}}, {{date.year_progress}} or a countdown's progress.")
                        } else if (binding.field == "progress" && (spec.data[binding.namespace] as? CountdownSource)?.from == null) {
                            err("$path.value", "binding", "$binding needs a from date on data source \"${binding.namespace}\".")
                        }
                    }
                    else -> err("$path.value", "value", "Use a number from 0 to 1 or one numeric binding.")
                }
            }
            is ShapeNode -> {
                checkRange(issues, "$path.size", node.size, Limits.SHAPE_SIZE_MIN, Limits.SHAPE_SIZE_MAX)
                node.width?.let { checkRange(issues, "$path.width", it, Limits.RECT_MIN, Limits.RECT_MAX) }
                node.height?.let { checkRange(issues, "$path.height", it, Limits.RECT_MIN, Limits.RECT_MAX) }
                checkRange(issues, "$path.radius", node.radius, 0, Limits.RADIUS_MAX)
                color("$path.color", node.color)
            }
        }
    }

    private fun checkTemplate(spec: DotSpec, path: String, value: String, issues: MutableList<Issue>) {
        val segments = try {
            Templates.parse(value)
        } catch (e: Templates.ParseError) {
            issues += Issue(path, "binding", e.message ?: "Malformed binding.")
            return
        }
        segments.filterIsInstance<Segment.Ref>().forEach { ref ->
            val def = Bindings.lookup(spec, ref.binding)
            when {
                def == null -> issues += Issue(path, "binding", "Unknown binding ${ref.binding}. ${hint(spec, ref.binding)}")
                def.kind == BindingKind.ICON -> issues += Issue(path, "binding", "${ref.binding} is an icon; use it in an icon node.")
                ref.binding.field.startsWith("progress") &&
                    (spec.data[ref.binding.namespace] as? CountdownSource)?.let { it.from == null } == true ->
                    issues += Issue(path, "binding", "${ref.binding} needs a from date on data source \"${ref.binding.namespace}\".")
            }
        }
    }

    private fun hint(spec: DotSpec, b: Binding): String {
        val ns = Bindings.globals[b.namespace]?.map { it.field }
            ?: spec.data[b.namespace]?.let { src -> Bindings.fieldsFor(src).map { it.field } }
        return if (ns != null) "Fields of ${b.namespace}: ${ns.joinToString()}."
        else "Namespaces: ${(Bindings.globals.keys + spec.data.keys).joinToString()}."
    }

    private fun checkText(issues: MutableList<Issue>, path: String, s: String, max: Int) {
        if (s.length > max) issues += Issue(path, "length", "Text is ${s.length} characters; the limit is $max.")
        if (urlLike.containsMatchIn(s)) issues += Issue(path, "url", "Links and web addresses are not allowed in widgets.")
        if (controlChars.containsMatchIn(s)) issues += Issue(path, "control_chars", "Remove control characters.")
    }

    private fun checkRange(issues: MutableList<Issue>, path: String, v: Int, min: Int, max: Int) {
        if (v < min || v > max) issues += Issue(path, "range", "Must be between $min and $max (got $v).")
    }

    private fun round1(d: Double) = (kotlin.math.round(d * 10) / 10).toString()
}
