package io.github.ajeshab.dotwidget.compose

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import io.github.ajeshab.dotwidget.IconPaths

/** ImageVectors for the bundled icon set, built from the shared [IconPaths] data. */
internal object Icons {
    private val cache = mutableMapOf<String, ImageVector>()

    fun vector(name: String): ImageVector? {
        cache[name]?.let { return it }
        val layers = IconPaths.icons[name] ?: return null
        val builder = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        layers.forEach { layer ->
            builder.group(scaleX = layer.scale, scaleY = layer.scale, pivotX = 12f, pivotY = 12f, translationY = layer.translateY) {
                val nodes = addPathNodes(layer.path)
                if (layer.stroke > 0f) {
                    addPath(
                        pathData = nodes,
                        stroke = SolidColor(Color.White),
                        strokeLineWidth = layer.stroke,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                } else {
                    addPath(pathData = nodes, fill = SolidColor(Color.White))
                }
            }
        }
        return builder.build().also { cache[name] = it }
    }
}
