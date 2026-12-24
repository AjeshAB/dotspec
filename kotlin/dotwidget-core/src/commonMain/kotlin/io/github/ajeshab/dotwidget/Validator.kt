package io.github.ajeshab.dotwidget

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
 * The DotWidget validator. Run it before saving, rendering or serving a spec. Its messages are
 * written to be read by people and can be fed back to a model that generated the spec.
 */
object DotWidgetValidator {
    private val reservedKeys = Bindings.globals.keys
    private val dataKey = Regex(Limits.DATA_KEY)
    private val urlLike = Regex(
        """(?i)(://|www\.|\b[a-z0-9-]+\.(com|net|org|in|io|app|xyz|me|co|ly|link|gg|tv)\b)""",
    )
    private val controlChars = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

    fun validate(json: String): ValidationResult = when (val r = DotWidgetJson.parse(json)) {
        is DotWidgetJson.ParseResult.Ok -> validate(r.spec)
        is DotWidgetJson.ParseResult.Error -> ValidationResult(listOf(Issue("$", "parse", r.message)))
    }

    fun validate(spec: DotWidgetSpec): ValidationResult {
        val issues = mutableListOf<Issue>()
        fun err(path: String, code: String, msg: String) { issues += Issue(path, code, msg) }
        fun warn(path: String, code: String, msg: String) { issues += Issue(path, code, msg, Severity.WARNING) }

        if (spec.v < Limits.V1 || spec.v > Limits.VERSION) {
            err("$.v", "version", "Unknown DotWidget version ${spec.v}; use 1, 2 or ${Limits.VERSION}.")
        } else {
            if (spec.v < 2) Versions.v2Features(spec).forEach { f ->
                err(f.path, "version", "This uses ${f.what}, which needs DotWidget v2; set \"v\": 2.")
            }
            if (spec.v < 3) Versions.v3Features(spec).forEach { f ->
                err(f.path, "version", "This uses ${f.what}, which needs DotWidget v3; set \"v\": 3.")
            }
        }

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

        spec.tap?.let { checkTap(spec, it, "$.tap", issues) }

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
        val maxNodes = Limits.maxNodes(spec.v)
        if (count > maxNodes) {
            val more = if (spec.v < 2 && count <= Limits.MAX_NODES_V2) " DotWidget v2 allows ${Limits.MAX_NODES_V2}." else ""
            err("$.root", "node_count", "Too many nodes ($count); the limit is $maxNodes.$more")
        }
        val depthLimit = Limits.maxDepth(spec.v)
        if (maxDepth > depthLimit) err("$.root", "depth", "Tree is $maxDepth levels deep; the limit is $depthLimit.")

        return ValidationResult(issues)
    }

    private fun checkNode(spec: DotWidgetSpec, node: Node, path: String, issues: MutableList<Issue>) {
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
            node.padTop?.let { checkRange(issues, "$path.padTop", it, 0, Limits.PADDING_MAX) }
            node.padBottom?.let { checkRange(issues, "$path.padBottom", it, 0, Limits.PADDING_MAX) }
            node.padStart?.let { checkRange(issues, "$path.padStart", it, 0, Limits.PADDING_MAX) }
            node.padEnd?.let { checkRange(issues, "$path.padEnd", it, 0, Limits.PADDING_MAX) }
            node.gradient?.let { g ->
                if (g.colors.size < 2 || g.colors.size > Limits.GRADIENT_MAX_COLORS) {
                    err("$path.gradient.colors", "gradient", "A gradient needs 2 or ${Limits.GRADIENT_MAX_COLORS} colours.")
                }
                g.colors.forEachIndexed { i, c -> color("$path.gradient.colors[$i]", c) }
                checkRange(issues, "$path.gradient.angle", g.angle, 0, 359)
            }
            color("$path.border", node.border)
            checkRange(issues, "$path.borderWidth", node.borderWidth, Limits.BORDER_MIN, Limits.BORDER_MAX)
            node.width?.let { checkRange(issues, "$path.width", it, Limits.BOX_MIN, Limits.BOX_MAX) }
            node.height?.let { checkRange(issues, "$path.height", it, Limits.BOX_MIN, Limits.BOX_MAX) }
            node.tap?.let { checkTap(spec, it, "$path.tap", issues) }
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
                node.size?.let { checkRange(issues, "$path.size", it, Limits.TEXT_SIZE_MIN, Limits.TEXT_SIZE_MAX) }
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
                checkRange(issues, "$path.segments", node.segments, 0, Limits.SEGMENTS_MAX)
                checkFraction(spec, "$path.value", node.value, issues)
            }
            is ShapeNode -> {
                checkRange(issues, "$path.size", node.size, Limits.SHAPE_SIZE_MIN, Limits.SHAPE_SIZE_MAX)
                node.width?.let { checkRange(issues, "$path.width", it, Limits.RECT_MIN, Limits.RECT_MAX) }
                node.height?.let { checkRange(issues, "$path.height", it, Limits.RECT_MIN, Limits.RECT_MAX) }
                checkRange(issues, "$path.radius", node.radius, 0, Limits.RADIUS_MAX)
                color("$path.color", node.color)
            }
            is ChartNode -> {
                if (node.values.size < Limits.CHART_MIN_VALUES || node.values.size > Limits.CHART_MAX_VALUES) {
                    err("$path.values", "values", "A chart needs ${Limits.CHART_MIN_VALUES} to ${Limits.CHART_MAX_VALUES} values.")
                }
                node.values.forEachIndexed { i, v ->
                    if (!v.isFinite() || v < 0.0 || v > Limits.CHART_VALUE_MAX) err("$path.values[$i]", "range", "Chart values go from 0 to ${Limits.CHART_VALUE_MAX.toLong()}.")
                }
                node.max?.let { if (!it.isFinite() || it <= 0.0 || it > Limits.CHART_VALUE_MAX) err("$path.max", "range", "max must be above 0 and at most ${Limits.CHART_VALUE_MAX.toLong()}.") }
                node.highlight?.let { if (it < 0 || it >= node.values.size) err("$path.highlight", "range", "highlight is an index into values: 0 to ${node.values.size - 1}.") }
                checkRange(issues, "$path.height", node.height, Limits.CHART_SIZE_MIN, Limits.CHART_SIZE_MAX)
                node.width?.let { checkRange(issues, "$path.width", it, Limits.CHART_SIZE_MIN, Limits.BOX_MAX) }
                checkRange(issues, "$path.gap", node.gap, 0, Limits.CHART_GAP_MAX)
                checkRange(issues, "$path.radius", node.radius, 0, Limits.CHART_RADIUS_MAX)
                checkRange(issues, "$path.thickness", node.thickness, Limits.LINE_MIN, Limits.LINE_MAX)
                color("$path.color", node.color)
                color("$path.dim", node.dim)
                color("$path.track", node.track)
            }
            is GridNode -> {
                checkRange(issues, "$path.rows", node.rows, 1, Limits.GRID_ROWS_MAX)
                checkRange(issues, "$path.cols", node.cols, 1, Limits.GRID_COLS_MAX)
                val cells = node.rows * node.cols
                if (cells > Limits.GRID_MAX_CELLS) err(path, "cells", "The grid has $cells cells; the limit is ${Limits.GRID_MAX_CELLS}.")
                if (node.values != null && node.progress != null) err(path, "grid", "Use values or progress, not both.")
                node.values?.let { vs ->
                    if (vs.size > cells) err("$path.values", "values", "values has ${vs.size} entries but the grid has $cells cells.")
                    val top = node.colors?.size?.toDouble() ?: 1.0
                    vs.forEachIndexed { i, v -> if (!v.isFinite() || v < 0.0 || v > top) err("$path.values[$i]", "range", "Grid values go from 0 to 1.") }
                }
                node.progress?.let { checkFraction(spec, "$path.progress", it, issues) }
                node.colors?.let { cs ->
                    if (cs.isEmpty() || cs.size > Limits.GRID_MAX_COLORS) err("$path.colors", "grid", "A palette has 1 to ${Limits.GRID_MAX_COLORS} colours.")
                    cs.forEachIndexed { i, c -> color("$path.colors[$i]", c) }
                    if (node.progress != null) err(path, "grid", "A palette needs values, not progress.")
                    node.values?.forEachIndexed { i, v ->
                        if (v != kotlin.math.floor(v) || v > cs.size) err("$path.values[$i]", "range", "With colors, values are whole numbers from 0 to ${cs.size}.")
                    }
                }
                checkRange(issues, "$path.cell", node.cell, Limits.CELL_MIN, Limits.CELL_MAX)
                checkRange(issues, "$path.gap", node.gap, 0, Limits.CELL_GAP_MAX)
                color("$path.color", node.color)
                color("$path.track", node.track)
            }
            is DotMatrixNode -> {
                checkText(issues, "$path.value", node.value, Limits.DOTMATRIX_MAX_LEN)
                checkTemplate(spec, "$path.value", node.value, issues)
                runCatching { Templates.parse(node.value) }.getOrNull()?.filterIsInstance<Segment.Literal>()?.let { lits ->
                    val bad = lits.joinToString("") { it.text }.filterNot { DotMatrixFont.supports(it) }.toSet()
                    if (bad.isNotEmpty()) err("$path.value", "glyph", "The dot-matrix font has no ${bad.joinToString(" ") { "\"$it\"" }}. It has digits, A to Z, space and : . , - + / % ' ! ? # °.")
                }
                checkRange(issues, "$path.dot", node.dot, Limits.DOT_MIN, Limits.DOT_MAX)
                checkRange(issues, "$path.gap", node.gap, 0, Limits.DOT_GAP_MAX)
                color("$path.color", node.color)
                color("$path.off", node.off)
            }
            is ClockNode -> {
                checkRange(issues, "$path.size", node.size, Limits.CLOCK_MIN, Limits.CLOCK_MAX)
                color("$path.face", node.face)
                color("$path.hands", node.hands)
                color("$path.accent", node.accent)
                color("$path.tickColor", node.tickColor)
                node.zone?.let { z ->
                    if (spec.data[z] !is ClockSource) err("$path.zone", "zone", "zone must name a clock data source, e.g. {\"dubai\": {\"source\": \"clock\", \"tz\": \"Asia/Dubai\"}}.")
                }
            }
            is ImageNode -> {
                if (!dataKey.matches(node.src)) err("$path.src", "image_src", "src is a key the app supplies a picture for: lowercase letters, digits and _, up to 16 chars. Links are not allowed.")
                node.width?.let { checkRange(issues, "$path.width", it, Limits.BOX_MIN, Limits.BOX_MAX) }
                node.height?.let { checkRange(issues, "$path.height", it, Limits.BOX_MIN, Limits.BOX_MAX) }
                checkRange(issues, "$path.radius", node.radius, 0, Limits.RADIUS_MAX)
                checkRange(issues, "$path.blur", node.blur, 0, Limits.BLUR_MAX)
                color("$path.scrim", node.scrim)
            }
        }
    }

    /** URL schemes a tap may never open: web pages, files, scripts, calls and messages. */
    val blockedSchemes = setOf("http", "https", "file", "ftp", "javascript", "data", "about", "blob", "content", "intent", "tel", "telprompt", "sms", "mailto", "facetime", "facetime-audio")

    private fun checkTap(spec: DotWidgetSpec, t: TapAction, path: String, issues: MutableList<Issue>) {
        fun err(p: String, msg: String) { issues += Issue(p, "tap", msg) }
        val sheetFields = t.text != null || t.rows.isNotEmpty()
        val appFields = t.android != null || t.ios != null
        when (t.kind) {
            TapKind.SHEET -> {
                if (t.title == null && t.text == null && t.rows.isEmpty()) err(path, "A sheet needs a title, text or rows.")
                if (appFields) err(path, "android and ios are only for do app.")
            }
            TapKind.APP -> {
                if (!appFields) err(path, "do app needs an android package, an ios URL scheme, or both.")
                if (sheetFields) err(path, "text and rows are only for do sheet.")
            }
            TapKind.ACTION -> {
                if (t.name == null || !Regex(Limits.ACTION_NAME).matches(t.name)) err("$path.name", "do action needs the name of one of the widget's actions: letters, digits and _.")
                t.args?.let { a ->
                    if (a.length > Limits.ACTION_ARGS_MAX) err("$path.args", "Action args are at most ${Limits.ACTION_ARGS_MAX} characters.")
                    val obj = runCatching { DotWidgetJson.json.parseToJsonElement(a) }.getOrNull()
                    if (obj !is kotlinx.serialization.json.JsonObject) err("$path.args", "Action args are a JSON object, like {\"i\": 3}.")
                }
                if (t.title != null || sheetFields || appFields) err(path, "do action takes only name and args.")
            }
            TapKind.OPEN, TapKind.NONE -> if (t.title != null || sheetFields || appFields || t.name != null || t.args != null) err(path, "do ${t.kind.name.lowercase()} takes no other fields.")
        }
        if (t.kind != TapKind.ACTION && (t.name != null || t.args != null)) err(path, "name and args are only for do action.")
        t.title?.let { checkText(issues, "$path.title", it, Limits.SHEET_TITLE_MAX); checkTemplate(spec, "$path.title", it, issues) }
        t.text?.let { checkText(issues, "$path.text", it, Limits.TEXT_MAX_LEN); checkTemplate(spec, "$path.text", it, issues) }
        if (t.rows.size > Limits.SHEET_MAX_ROWS) err("$path.rows", "At most ${Limits.SHEET_MAX_ROWS} rows.")
        t.rows.forEachIndexed { i, r ->
            checkText(issues, "$path.rows[$i].label", r.label, Limits.SHEET_LABEL_MAX)
            checkTemplate(spec, "$path.rows[$i].label", r.label, issues)
            checkText(issues, "$path.rows[$i].value", r.value, Limits.SHEET_LABEL_MAX)
            checkTemplate(spec, "$path.rows[$i].value", r.value, issues)
        }
        t.android?.let { if (!Regex(Limits.ANDROID_PACKAGE).matches(it) || it.length > 100) err("$path.android", "Use an Android package id like com.spotify.music.") }
        t.ios?.let {
            if (!Regex(Limits.IOS_SCHEME).matches(it)) err("$path.ios", "Use an iOS URL scheme name like spotify, without :// or a path.")
            else if (it.lowercase() in blockedSchemes) err("$path.ios", "Taps open apps, not web pages, files, calls or messages.")
        }
    }

    private fun checkFraction(spec: DotWidgetSpec, path: String, value: String, issues: MutableList<Issue>) {
        fun err(code: String, msg: String) { issues += Issue(path, code, msg) }
        val literal = value.trim().toDoubleOrNull()
        val binding = Templates.singleBinding(value)
        when {
            literal != null -> if (literal < 0.0 || literal > 1.0) err("range", "Progress value must be between 0 and 1.")
            binding != null -> {
                val def = Bindings.lookup(spec, binding)
                if (def == null || def.kind != BindingKind.NUMBER) {
                    err("binding", "$binding is not a numeric binding. Try {{battery.fraction}}, {{date.year_progress}} or a countdown's progress.")
                } else if (binding.field == "progress" && (spec.data[binding.namespace] as? CountdownSource)?.from == null) {
                    err("binding", "$binding needs a from date on data source \"${binding.namespace}\".")
                }
            }
            else -> err("value", "Use a number from 0 to 1 or one numeric binding.")
        }
    }

    private fun checkTemplate(spec: DotWidgetSpec, path: String, value: String, issues: MutableList<Issue>) {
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

    private fun hint(spec: DotWidgetSpec, b: Binding): String {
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
