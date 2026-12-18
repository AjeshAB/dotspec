package io.github.ajeshab.dotspec.schema

import io.github.ajeshab.dotspec.IconPaths
import java.io.File

/** Writes one Android vector drawable per bundled icon: res/drawable/dotspec_icon_<name>.xml. */
fun main(args: Array<String>) {
    val dir = File(args.firstOrNull() ?: "android/dotspec-glance/src/main/res/drawable")
    dir.mkdirs()
    IconPaths.icons.forEach { (name, layers) ->
        val body = layers.joinToString("\n") { layer ->
            val paint = if (layer.stroke > 0f) {
                """android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" android:strokeWidth="${layer.stroke}" android:strokeLineCap="round" android:strokeLineJoin="round""""
            } else {
                """android:fillColor="#FFFFFFFF""""
            }
            val path = """<path android:pathData="${layer.path}" $paint />"""
            if (layer.scale == 1f && layer.translateY == 0f) "    $path"
            else """    <group android:pivotX="12" android:pivotY="12" android:scaleX="${layer.scale}" android:scaleY="${layer.scale}" android:translateY="${layer.translateY}">
        $path
    </group>"""
        }
        File(dir, "dotspec_icon_$name.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<!-- Generated from dotspec-core IconPaths.kt by :dotspec-core:generateAndroidIcons. Do not edit. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
$body
</vector>
""",
        )
    }
    println("Wrote ${IconPaths.icons.size} icons to ${dir.absolutePath}")
}
