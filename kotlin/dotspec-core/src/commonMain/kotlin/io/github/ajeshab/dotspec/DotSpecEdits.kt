package io.github.ajeshab.dotspec

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** set replaces or adds a value; add inserts into a list (at the index, or at the end); remove deletes. */
@Serializable
enum class EditKind {
    @kotlinx.serialization.SerialName("set") SET,
    @kotlinx.serialization.SerialName("add") ADD,
    @kotlinx.serialization.SerialName("remove") REMOVE,
}

/**
 * One change to a spec. path uses the validator's paths, like `$.root.children[0].rules.lives`.
 * For add, path names a list, or a place in it (`$.root.children[1]` inserts before item 1).
 */
@Serializable
data class EditOp(
    val op: EditKind,
    val path: String,
    val value: JsonElement? = null,
)

/** A list of edits, as AI makers and the server API send them: {"ops": [...]}. */
@Serializable
data class EditBatch(val ops: List<EditOp>)

/**
 * Small, checked edits to a DotSpec, so a builder UI or a model can change one value without
 * resending the whole spec. Edits work on the JSON, then the result is parsed and validated.
 *
 * ```
 * DotSpecEdits.apply(json, listOf(
 *     EditOp(EditKind.SET, "$.root.children[0].rules.lives", JsonPrimitive(3)),
 *     EditOp(EditKind.ADD, "$.root.children[0].rules.when", Json.parseToJsonElement("""{"value":"score","at":10,"speed":6}""")),
 * ))
 * ```
 */
object DotSpecEdits {
    const val MAX_OPS = 64

    data class Result(val json: String?, val issues: List<Issue>) {
        val ok get() = json != null && issues.none { it.severity == Severity.ERROR }
    }

    /** One step of a path: a key or a list index. */
    sealed interface Step {
        data class Key(val name: String) : Step
        data class Index(val i: Int) : Step
    }

    private val stepRe = Regex("""\.([A-Za-z_][A-Za-z0-9_]*)|\[(\d{1,4})]""")

    /** Splits `$.a.b[2].c` into steps; null when the path is not in that form. */
    fun parsePath(path: String): List<Step>? {
        if (!path.startsWith("$")) return null
        val rest = path.substring(1)
        val out = mutableListOf<Step>()
        var at = 0
        while (at < rest.length) {
            val m = stepRe.matchAt(rest, at) ?: return null
            out += m.groupValues[1].takeIf { it.isNotEmpty() }?.let { Step.Key(it) } ?: Step.Index(m.groupValues[2].toInt())
            at = m.range.last + 1
        }
        return out
    }

    fun apply(specJson: String, ops: List<EditOp>): Result {
        if (ops.size > MAX_OPS) return Result(null, listOf(Issue("$", "edit", "At most $MAX_OPS edits at once.")))
        var root: JsonElement = runCatching { Json.parseToJsonElement(specJson) }.getOrElse {
            return Result(null, listOf(Issue("$", "parse", "The spec is not JSON.")))
        }
        ops.forEachIndexed { i, op ->
            val steps = parsePath(op.path) ?: return Result(null, listOf(Issue("ops[$i].path", "edit", "Paths look like \$.root.children[0].color.")))
            if (steps.isEmpty() && op.op != EditKind.SET) return Result(null, listOf(Issue("ops[$i].path", "edit", "Only set can replace the whole spec.")))
            if (op.op != EditKind.REMOVE && op.value == null) return Result(null, listOf(Issue("ops[$i].value", "edit", "${op.op.name.lowercase()} needs a value.")))
            root = runCatching { edit(root, steps, op) }.getOrElse { e ->
                return Result(null, listOf(Issue("ops[$i].path", "edit", e.message ?: "Can't apply this edit.")))
            }
        }
        val text = root.toString()
        val issues = DotSpecValidator.validate(text).issues
        return Result(text, issues)
    }

    fun apply(specJson: String, batchJson: String): Result {
        val batch = runCatching { Json.decodeFromString(EditBatch.serializer(), batchJson) }.getOrElse {
            return Result(null, listOf(Issue("ops", "edit", "Edits look like {\"ops\": [{\"op\": \"set\", \"path\": \"\$.theme.accent\", \"value\": \"#FF4D2E\"}]}.")))
        }
        return apply(specJson, batch.ops)
    }

    private fun edit(node: JsonElement, steps: List<Step>, op: EditOp): JsonElement {
        if (steps.isEmpty()) return op.value!!
        val head = steps.first()
        val last = steps.size == 1
        return when (head) {
            is Step.Key -> {
                val obj = node as? JsonObject ?: error("${head.name} is not inside an object.")
                val map = obj.toMutableMap()
                if (last) {
                    when (op.op) {
                        EditKind.SET -> map[head.name] = op.value!!
                        EditKind.REMOVE -> if (map.remove(head.name) == null) error("There is no ${head.name} to remove.")
                        EditKind.ADD -> {
                            val list = (map[head.name] ?: JsonArray(emptyList())) as? JsonArray ?: error("${head.name} is not a list.")
                            map[head.name] = JsonArray(list + op.value!!)
                        }
                    }
                } else {
                    val child = map[head.name] ?: if (steps[1] is Step.Key && op.op == EditKind.SET) JsonObject(emptyMap()) else error("There is no ${head.name}.")
                    map[head.name] = edit(child, steps.drop(1), op)
                }
                JsonObject(map)
            }
            is Step.Index -> {
                val arr = node as? JsonArray ?: error("[${head.i}] is not inside a list.")
                val list = arr.toMutableList()
                if (last) {
                    when (op.op) {
                        EditKind.SET -> { if (head.i !in list.indices) error("There is no item ${head.i}."); list[head.i] = op.value!! }
                        EditKind.REMOVE -> { if (head.i !in list.indices) error("There is no item ${head.i}."); list.removeAt(head.i) }
                        EditKind.ADD -> { if (head.i > list.size) error("Item ${head.i} is past the end."); list.add(head.i, op.value!!) }
                    }
                } else {
                    if (head.i !in list.indices) error("There is no item ${head.i}.")
                    list[head.i] = edit(list[head.i], steps.drop(1), op)
                }
                JsonArray(list)
            }
        }
    }

    /** Convenience: a set op from a plain value. */
    fun set(path: String, value: Any?): EditOp = EditOp(EditKind.SET, path, toJson(value))
    fun add(path: String, value: Any?): EditOp = EditOp(EditKind.ADD, path, toJson(value))
    fun remove(path: String): EditOp = EditOp(EditKind.REMOVE, path)

    private fun toJson(v: Any?): JsonElement = when (v) {
        null -> kotlinx.serialization.json.JsonNull
        is JsonElement -> v
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is String -> JsonPrimitive(v)
        is List<*> -> JsonArray(v.map { toJson(it) })
        is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to toJson(it.value) })
        else -> error("Unsupported value ${v::class.simpleName}")
    }
}
