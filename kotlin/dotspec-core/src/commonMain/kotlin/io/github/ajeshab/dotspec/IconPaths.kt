package io.github.ajeshab.dotspec

/**
 * Vector data for the bundled icon set, on a 24x24 canvas. One source for every renderer:
 * the Android vector drawables are generated from it (:dotspec-core:generateAndroidIcons),
 * and the Compose preview builds ImageVectors from it. iOS maps names to SF Symbols.
 */
object IconPaths {
    data class Layer(
        val path: String,
        /** Stroke width; 0 means filled. */
        val stroke: Float = 0f,
        val scale: Float = 1f,
        val translateY: Float = 0f,
    )

    private const val CLOUD =
        "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96z"

    val icons: Map<String, List<Layer>> = mapOf(
        "sun" to listOf(
            Layer("M12,8a4,4 0,1 1,0 8a4,4 0,1 1,0 -8z"),
            Layer(
                "M12,2v2.5M12,19.5v2.5M2,12h2.5M19.5,12h2.5M4.9,4.9l1.8,1.8M17.3,17.3l1.8,1.8M4.9,19.1l1.8,-1.8M17.3,6.7l1.8,-1.8",
                stroke = 2f,
            ),
        ),
        "moon" to listOf(Layer("M21,12.79A9,9 0,1 1,11.21 3a7,7 0,0 0,9.79 9.79z")),
        "cloud" to listOf(Layer(CLOUD)),
        "rain" to listOf(
            Layer(CLOUD, scale = 0.85f, translateY = -1f),
            Layer("M8,19v2.5M12,18.5v3M16,19v2.5", stroke = 2f),
        ),
        "snow" to listOf(Layer("M12,3v18M4.2,7.5l15.6,9M4.2,16.5l15.6,-9", stroke = 2f)),
        "bolt" to listOf(Layer("M7,2v11h3v9l7,-12h-4l4,-8z")),
        "drop" to listOf(Layer("M12,2.69l5.66,5.66a8,8 0,1 1,-11.31 0z")),
        "battery" to listOf(
            Layer("M3,7h15a1,1 0,0 1,1 1v8a1,1 0,0 1,-1 1h-15a1,1 0,0 1,-1 -1v-8a1,1 0,0 1,1 -1z", stroke = 2f),
            Layer("M21,10v4", stroke = 2f),
            Layer("M5,9.5h9v5h-9z"),
        ),
        "heart" to listOf(
            Layer("M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z"),
        ),
        "star" to listOf(Layer("M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z")),
        "sparkle" to listOf(Layer("M12,2l2.4,7.6L22,12l-7.6,2.4L12,22l-2.4,-7.6L2,12l7.6,-2.4z")),
        "check" to listOf(Layer("M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")),
        "clock" to listOf(
            Layer("M12,3a9,9 0,1 1,0 18a9,9 0,1 1,0 -18z", stroke = 2f),
            Layer("M12,7v5l3,2", stroke = 2f),
        ),
        "calendar" to listOf(
            Layer("M4,6h16v14h-16z", stroke = 2f),
            Layer("M4,10h16M8,3v4M16,3v4", stroke = 2f),
        ),
        "pin" to listOf(
            Layer("M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 -2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z"),
        ),
        "music" to listOf(
            Layer("M9,18V5l12,-2v13", stroke = 2f),
            Layer("M6,15a3,3 0,1 1,0 6a3,3 0,1 1,0 -6zM18,13a3,3 0,1 1,0 6a3,3 0,1 1,0 -6z"),
        ),
    )

    /** SF Symbol names used by the iOS renderer. */
    val sfSymbols: Map<String, String> = mapOf(
        "sun" to "sun.max.fill", "moon" to "moon.fill", "cloud" to "cloud.fill", "rain" to "cloud.rain.fill",
        "snow" to "snowflake", "bolt" to "bolt.fill", "drop" to "drop.fill", "battery" to "battery.75percent",
        "heart" to "heart.fill", "star" to "star.fill", "sparkle" to "sparkle", "check" to "checkmark",
        "clock" to "clock", "calendar" to "calendar", "pin" to "mappin", "music" to "music.note",
    )
}
