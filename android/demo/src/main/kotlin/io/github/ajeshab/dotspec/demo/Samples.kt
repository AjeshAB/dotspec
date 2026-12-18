package io.github.ajeshab.dotspec.demo

import android.content.Context
import io.github.ajeshab.dotspec.DotSpec
import io.github.ajeshab.dotspec.DotSpecJson
import io.github.ajeshab.dotspec.DotSpecValidator
import io.github.ajeshab.dotspec.WidgetSize

/** A bundled sample, read from the repo's samples/ folder (packaged as assets). */
data class Sample(val file: String, val spec: DotSpec) {
    /** "05-small-new-year-countdown.json" becomes "New year countdown". */
    val title: String
        get() = file.removeSuffix(".json").split('-').drop(2).joinToString(" ")
            .replaceFirstChar { it.uppercase() }
}

object Samples {
    @Volatile private var cache: List<Sample>? = null

    /** Every sample that parses and validates, in file order. */
    fun all(context: Context): List<Sample> = cache ?: synchronized(this) {
        cache ?: load(context).also { cache = it }
    }

    fun forSize(context: Context, size: WidgetSize): List<Sample> = all(context).filter { it.spec.size == size }

    private fun load(context: Context): List<Sample> {
        val assets = context.applicationContext.assets
        return assets.list("").orEmpty()
            .filter { it.endsWith(".json") && it.first().isDigit() }
            .sorted()
            .mapNotNull { file ->
                val text = assets.open(file).bufferedReader().use { it.readText() }
                val parsed = DotSpecJson.parse(text) as? DotSpecJson.ParseResult.Ok ?: return@mapNotNull null
                if (DotSpecValidator.validate(parsed.spec).isValid) Sample(file, parsed.spec) else null
            }
    }
}
