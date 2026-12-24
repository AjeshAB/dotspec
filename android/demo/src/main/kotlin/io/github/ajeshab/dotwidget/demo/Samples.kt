package io.github.ajeshab.dotwidget.demo

import android.content.Context
import io.github.ajeshab.dotwidget.WidgetSize

/** A bundled JavaScript sample, read from the repo's samples/ folder (packaged as assets). */
data class Sample(val file: String, val source: String) {
    /** "05-small-new-year-countdown.js" becomes "New year countdown". */
    val title: String
        get() = file.removeSuffix(".js").split('-').drop(2).joinToString(" ").replaceFirstChar { it.uppercase() }

    /** The size in the file name, the one the gallery shows. */
    val size: WidgetSize
        get() = WidgetSize.entries.first { "-${it.id}-" in file }
}

object Samples {
    @Volatile private var cache: List<Sample>? = null

    fun all(context: Context): List<Sample> = cache ?: synchronized(this) {
        cache ?: load(context).also { cache = it }
    }

    fun forSize(context: Context, size: WidgetSize): List<Sample> = all(context).filter { it.size == size }

    private fun load(context: Context): List<Sample> {
        val assets = context.applicationContext.assets
        return assets.list("").orEmpty()
            .filter { it.endsWith(".js") && it.first().isDigit() }
            .sorted()
            .map { file -> Sample(file, assets.open(file).bufferedReader().use { it.readText() }) }
    }
}
