package com.kuneplay.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lucide Design System Iconography for Euthopiar.
 * Standard 2.0px stroke width with round line caps & joins.
 * Perfectly sized and optically centered on a 24x24 grid.
 * Filled action icons (Play, Pause, FastForward, BookmarkFilled) have solid interior fill
 * so tinting (e.g. Color.Black, Color.White) fills completely solid.
 */
object LucideIcons {

    private fun strokedIcon(name: String, vararg paths: String, strokeWidth: Float = 2.0f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.White),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private fun filledIcon(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p),
                fill = SolidColor(Color.White)
            )
        }
        return builder.build()
    }

    private fun compositeIcon(
        name: String,
        strokedPaths: List<String> = emptyList(),
        filledPaths: List<String> = emptyList(),
        strokeWidth: Float = 2.0f
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (p in strokedPaths) {
            builder.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.White),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        for (p in filledPaths) {
            builder.addPath(
                pathData = addPathNodes(p),
                fill = SolidColor(Color.White)
            )
        }
        return builder.build()
    }

    /**
     * Solid filled Play arrow with rounded corners, sized optically (10x12) to match
     * standard play buttons perfectly without oversized bloating.
     */
    val Play: ImageVector by lazy {
        filledIcon(
            "Play",
            "M 8.5 7.2 a 1.4 1.4 0 0 1 2.1 -1.2 l 7.4 4.3 a 1.4 1.4 0 0 1 0 2.4 l -7.4 4.3 a 1.4 1.4 0 0 1 -2.1 -1.2 z"
        )
    }

    val PlayFilled: ImageVector by lazy { Play }

    /**
     * Solid filled Pause bars (two vertical rounded pills) matching Play's optical height.
     */
    val Pause: ImageVector by lazy {
        filledIcon(
            "Pause",
            "M 8.0 6.0 a 1.5 1.5 0 0 1 1.5 1.5 v 9.0 a 1.5 1.5 0 0 1 -3.0 0 v -9.0 a 1.5 1.5 0 0 1 1.5 -1.5 z",
            "M 16.0 6.0 a 1.5 1.5 0 0 1 1.5 1.5 v 9.0 a 1.5 1.5 0 0 1 -3.0 0 v -9.0 a 1.5 1.5 0 0 1 1.5 -1.5 z"
        )
    }

    /**
     * Solid filled FastForward (two rounded triangles).
     */
    val FastForward: ImageVector by lazy {
        filledIcon(
            "FastForward",
            "M 5.5 7.8 a 1.2 1.2 0 0 1 1.8 -1.0 l 5.2 3.8 a 1.2 1.2 0 0 1 0 2.0 l -5.2 3.8 a 1.2 1.2 0 0 1 -1.8 -1.0 z",
            "M 12.5 7.8 a 1.2 1.2 0 0 1 1.8 -1.0 l 5.2 3.8 a 1.2 1.2 0 0 1 0 2.0 l -5.2 3.8 a 1.2 1.2 0 0 1 -1.8 -1.0 z"
        )
    }

    val VolumeUp: ImageVector by lazy {
        strokedIcon(
            "VolumeUp",
            "M 11 5.5 a 0.8 0.8 0 0 0 -1.3 -0.6 l -3.2 2.6 H 4.5 a 1 1 0 0 0 -1 1 v 7 a 1 1 0 0 0 1 1 h 2.0 l 3.2 2.6 a 0.8 0.8 0 0 0 1.3 -0.6 z",
            "M 14.5 9.5 a 3.5 3.5 0 0 1 0 5",
            "M 17.5 6.5 a 7.5 7.5 0 0 1 0 11"
        )
    }

    val VolumeDown: ImageVector by lazy {
        strokedIcon(
            "VolumeDown",
            "M 11 5.5 a 0.8 0.8 0 0 0 -1.3 -0.6 l -3.2 2.6 H 4.5 a 1 1 0 0 0 -1 1 v 7 a 1 1 0 0 0 1 1 h 2.0 l 3.2 2.6 a 0.8 0.8 0 0 0 1.3 -0.6 z",
            "M 14.5 9.5 a 3.5 3.5 0 0 1 0 5"
        )
    }

    val VolumeMute: ImageVector by lazy {
        strokedIcon(
            "VolumeMute",
            "M 11 5.5 a 0.8 0.8 0 0 0 -1.3 -0.6 l -3.2 2.6 H 4.5 a 1 1 0 0 0 -1 1 v 7 a 1 1 0 0 0 1 1 h 2.0 l 3.2 2.6 a 0.8 0.8 0 0 0 1.3 -0.6 z",
            "m 15 9.5 l 4.5 4.5",
            "m 19.5 9.5 l -4.5 4.5"
        )
    }

    val Fullscreen: ImageVector by lazy {
        strokedIcon(
            "Fullscreen",
            "M 8 4 H 5 a 1 1 0 0 0 -1 1 v 3",
            "M 16 4 h 3 a 1 1 0 0 1 1 1 v 3",
            "M 4 16 v 3 a 1 1 0 0 0 1 1 h 3",
            "M 20 16 v 3 a 1 1 0 0 1 -1 1 h -3"
        )
    }

    val FullscreenExit: ImageVector by lazy {
        strokedIcon(
            "FullscreenExit",
            "M 4 8 h 3 a 1 1 0 0 0 1 -1 V 4",
            "M 20 8 h -3 a 1 1 0 0 1 -1 -1 V 4",
            "M 4 16 h 3 a 1 1 0 0 1 1 1 v 3",
            "M 20 16 h -3 a 1 1 0 0 0 -1 1 v 3"
        )
    }

    val Bookmark: ImageVector by lazy {
        strokedIcon(
            "Bookmark",
            "M 7 4 a 2 2 0 0 1 2 -2 h 6 a 2 2 0 0 1 2 2 v 16.5 a 0.8 0.8 0 0 1 -1.2 0.7 L 12 18.5 l -3.8 2.7 A 0.8 0.8 0 0 1 7 20.5 z"
        )
    }

    val BookmarkFilled: ImageVector by lazy {
        filledIcon(
            "BookmarkFilled",
            "M 7 4 a 2 2 0 0 1 2 -2 h 6 a 2 2 0 0 1 2 2 v 16.5 a 0.8 0.8 0 0 1 -1.2 0.7 L 12 18.5 l -3.8 2.7 A 0.8 0.8 0 0 1 7 20.5 z"
        )
    }

    val BookmarkAdd: ImageVector by lazy {
        strokedIcon(
            "BookmarkAdd",
            "M 7 4 a 2 2 0 0 1 2 -2 h 6 a 2 2 0 0 1 2 2 v 16.5 a 0.8 0.8 0 0 1 -1.2 0.7 L 12 18.5 l -3.8 2.7 A 0.8 0.8 0 0 1 7 20.5 z",
            "M 12 7 v 4",
            "M 10 9 h 4"
        )
    }

    val Cast: ImageVector by lazy {
        compositeIcon(
            name = "Cast",
            strokedPaths = listOf(
                "M3,8V6.5A2.5,2.5 0 0 1 5.5,4H18.5A2.5,2.5 0 0 1 21,6.5V17.5A2.5,2.5 0 0 1 18.5,20H14",
                "M3.5,15.5A4.5,4.5 0 0 1 8,20M3.5,11.5A8.5,8.5 0 0 1 12,20"
            ),
            filledPaths = listOf(
                "M2.5,19.7a1.3,1.3 0 1,0 2.6,0a1.3,1.3 0 1,0 -2.6,0z"
            )
        )
    }

    val CastConnected: ImageVector by lazy { Cast }

    val Lock: ImageVector by lazy {
        compositeIcon(
            name = "Lock",
            strokedPaths = listOf("M8,10.5V7.5A4,4 0 0 1 16,7.5V10.5"),
            filledPaths = listOf(
                "M7.5,10.5H16.5a3,3 0 0 1 3,3V18.5a3,3 0 0 1 -3,3H7.5a3,3 0 0 1 -3,-3V13.5a3,3 0 0 1 3,-3zM10.5,15a1.5,1.5 0 1,0 3,0a1.5,1.5 0 1,0 -3,0zM12,16.6H12a0.8,0.8 0 0 1 0.8,0.8V18.4a0.8,0.8 0 0 1 -0.8,0.8H12a0.8,0.8 0 0 1 -0.8,-0.8V17.4a0.8,0.8 0 0 1 0.8,-0.8z"
            )
        )
    }

    val Unlock: ImageVector by lazy {
        compositeIcon(
            name = "Unlock",
            strokedPaths = listOf("M8,10.5V6.5A4,4 0 0 1 16,6.5V7.5"),
            filledPaths = listOf(
                "M7.5,10.5H16.5a3,3 0 0 1 3,3V18.5a3,3 0 0 1 -3,3H7.5a3,3 0 0 1 -3,-3V13.5a3,3 0 0 1 3,-3zM10.5,15a1.5,1.5 0 1,0 3,0a1.5,1.5 0 1,0 -3,0zM12,16.6H12a0.8,0.8 0 0 1 0.8,0.8V18.4a0.8,0.8 0 0 1 -0.8,0.8H12a0.8,0.8 0 0 1 -0.8,-0.8V17.4a0.8,0.8 0 0 1 0.8,-0.8z"
            )
        )
    }

    val Pip: ImageVector by lazy {
        compositeIcon(
            name = "Pip",
            strokedPaths = listOf("M6,4.5H18a3.5,3.5 0 0 1 3.5,3.5V16a3.5,3.5 0 0 1 -3.5,3.5H6a3.5,3.5 0 0 1 -3.5,-3.5V8a3.5,3.5 0 0 1 3.5,-3.5z"),
            filledPaths = listOf("M13.5,11.5H18a1.5,1.5 0 0 1 1.5,1.5V15.5a1.5,1.5 0 0 1 -1.5,1.5H13.5a1.5,1.5 0 0 1 -1.5,-1.5V13a1.5,1.5 0 0 1 1.5,-1.5z")
        )
    }

    val Speed: ImageVector by lazy {
        compositeIcon(
            name = "Speed",
            strokedPaths = listOf(
                "M5.64,19.36A9,9 0 1 1 18.36,19.36",
                "M12,6.3V7.7M4.6,13H6M18,13H19.4M6.8,7.8L7.8,8.8",
                "M12,13L16.4,8.8"
            ),
            filledPaths = listOf(
                "M10.2,13a1.8,1.8 0 1,0 3.6,0a1.8,1.8 0 1,0 -3.6,0z"
            )
        )
    }

    val Tune: ImageVector by lazy {
        strokedIcon(
            "Tune",
            "M3,6H7M11,6H21M3,12H13M17,12H21M3,18H8M12,18H21",
            "M9,4A2,2 0,1 1,9 8A2,2 0,1 1,9 4ZM15,10A2,2 0,1 1,15 14A2,2 0,1 1,15 10ZM10,16A2,2 0,1 1,10 20A2,2 0,1 1,10 16Z"
        )
    }

    val AspectRatio: ImageVector by lazy {
        strokedIcon(
            "AspectRatio",
            "M6,5H18a3.5,3.5 0 0 1 3.5,3.5V15.5a3.5,3.5 0 0 1 -3.5,3.5H6a3.5,3.5 0 0 1 -3.5,-3.5V8.5a3.5,3.5 0 0 1 3.5,-3.5z",
            "M7,10.5V8H9.5M17,13.5V16H14.5"
        )
    }

    val Episodes: ImageVector by lazy {
        compositeIcon(
            name = "Episodes",
            strokedPaths = listOf(
                "M5.5,9H18.5a2.5,2.5 0 0 1 2.5,2.5V18.5a2.5,2.5 0 0 1 -2.5,2.5H5.5a2.5,2.5 0 0 1 -2.5,-2.5V11.5a2.5,2.5 0 0 1 2.5,-2.5z",
                "M3,9L2.5,5L20.5,2.6L21,9",
                "M7.5,9L10,4.1M13,9L15.5,3.4"
            ),
            filledPaths = listOf(
                "M10,12.5L15,15L10,17.5Z"
            )
        )
    }

    val NightMode: ImageVector by lazy {
        strokedIcon(
            "NightMode",
            "M14.5,4.05A8.5,8.5 0,1 0,14.5 19.95A8.5,8.5 0,0 1,14.5 4.05Z",
            "M13,12C14.3,9.25 15.7,9.25 17,12C18.3,14.75 19.7,14.75 21,12"
        )
    }

    val External: ImageVector by lazy {
        strokedIcon(
            "External",
            "M18,13.5V18A2.5,2.5 0 0 1 15.5,20.5H6A2.5,2.5 0 0 1 3.5,18V8.5A2.5,2.5 0 0 1 6,6H10.5",
            "M14,3.5H20.5V10M20.5,3.5L11,13"
        )
    }

    val Close: ImageVector by lazy {
        strokedIcon(
            "Close",
            "M18,6L6,18",
            "M6,6L18,18"
        )
    }

    val Plus: ImageVector by lazy {
        strokedIcon(
            "Plus",
            "M12,5V19",
            "M5,12H19"
        )
    }

    val Check: ImageVector by lazy {
        strokedIcon(
            "Check",
            "M20,6L9,17L4,12"
        )
    }

    val ChevronDown: ImageVector by lazy {
        strokedIcon(
            "ChevronDown",
            "M6,9L12,15L18,9"
        )
    }

    val ChevronRight: ImageVector by lazy {
        strokedIcon(
            "ChevronRight",
            "M9,18L15,12L9,6"
        )
    }

    val ArrowBack: ImageVector by lazy {
        strokedIcon(
            "ArrowBack",
            "M19,12H5",
            "M12,19L5,12L12,5"
        )
    }

    val ArrowForward: ImageVector by lazy {
        strokedIcon(
            "ArrowForward",
            "M5,12H19",
            "M12,5L19,12L12,19"
        )
    }

    val Info: ImageVector by lazy {
        strokedIcon(
            "Info",
            "M12,2A10,10 0 1 1 12,22A10,10 0 1 1 12,2Z",
            "M12,16V12",
            "M12,8H12.01"
        )
    }

    val Share: ImageVector by lazy {
        strokedIcon(
            "Share",
            "M18,2A3,3 0 1 1 18,8A3,3 0 1 1 18,2Z",
            "M6,9A3,3 0 1 1 6,15A3,3 0 1 1 6,9Z",
            "M18,16A3,3 0 1 1 18,22A3,3 0 1 1 18,16Z",
            "M8.59,13.51L15.42,17.49",
            "M15.41,6.51L8.59,10.49"
        )
    }

    val Search: ImageVector by lazy {
        strokedIcon(
            "Search",
            "M11,3A8,8 0 1 1 11,19A8,8 0 1 1 11,3Z",
            "M21,21L16.65,16.65"
        )
    }

    val Download: ImageVector by lazy {
        strokedIcon(
            "Download",
            "M21,15V19A2,2 0 0 1 19,21H5A2,2 0 0 1 3,19V15",
            "M7,10L12,15L17,10",
            "M12,15V3"
        )
    }

    val Clock: ImageVector by lazy {
        strokedIcon(
            "Clock",
            "M12,2A10,10 0 1 1 12,22A10,10 0 1 1 12,2Z",
            "M12,6V12L16,14"
        )
    }

    val Wifi: ImageVector by lazy {
        strokedIcon(
            "Wifi",
            "M12,20H12.01",
            "M2,8.82A15,15 0 0 1 22,8.82",
            "M5,12.86A10,10 0 0 1 19,12.86",
            "M8.5,16.43A5,5 0 0 1 15.5,16.43"
        )
    }

    val WifiOff: ImageVector by lazy {
        strokedIcon(
            "WifiOff",
            "M12,20H12.01",
            "M8.5,16.43A5,5 0 0 1 15.5,16.43",
            "M5,12.86A10,10 0 0 1 10.17,10.17",
            "M19,12.86A10,10 0 0 0 16.99,11.34",
            "M2,8.82A15,15 0 0 1 6.18,6.18",
            "M22,8.82A15,15 0 0 0 10.71,5.06",
            "M2,2L22,22"
        )
    }

    val AlertCircle: ImageVector by lazy {
        strokedIcon(
            "AlertCircle",
            "M12,2A10,10 0 1 1 12,22A10,10 0 1 1 12,2Z",
            "M12,8V12",
            "M12,16H12.01"
        )
    }

    val Film: ImageVector by lazy {
        strokedIcon(
            "Film",
            "M5,3H19A2,2 0 0 1 21,5V19A2,2 0 0 1 19,21H5A2,2 0 0 1 3,19V5A2,2 0 0 1 5,3Z",
            "M7,3V21",
            "M17,3V21",
            "M3,12H21",
            "M3,7.5H7",
            "M3,16.5H7",
            "M17,7.5H21",
            "M17,16.5H21"
        )
    }

    val Tv: ImageVector by lazy {
        strokedIcon(
            "Tv",
            "M4,7H20A2,2 0 0 1 22,9V18A2,2 0 0 1 20,20H4A2,2 0 0 1 2,18V9A2,2 0 0 1 4,7Z",
            "M17,2L12,7L7,2"
        )
    }

    val EyeOff: ImageVector by lazy {
        strokedIcon(
            "EyeOff",
            "M17.94,17.94A10.07,10.07 0 0 1 12,20C5,20 1,12 1,12A18.45,18.45 0 0 1 6.06,6.06",
            "M9.9,4.24A9.12,9.12 0 0 1 12,4C19,4 23,12 23,12A18.5,18.5 0 0 1 20.84,15.19",
            "M14.12,14.12A3,3 0 1 1 9.88,9.88",
            "M1,1L23,23"
        )
    }

    val Clipboard: ImageVector by lazy {
        strokedIcon(
            "Clipboard",
            "M16,4H18A2,2 0 0 1 20,6V20A2,2 0 0 1 18,22H6A2,2 0 0 1 4,20V6A2,2 0 0 1 6,4H8",
            "M9,2H15A1,1 0 0 1 16,3V5A1,1 0 0 1 15,6H9A1,1 0 0 1 8,5V3A1,1 0 0 1 9,2Z"
        )
    }

    val ListPlus: ImageVector by lazy {
        strokedIcon(
            "ListPlus",
            "M11,12H3",
            "M16,6H3",
            "M16,18H3",
            "M18,9V15",
            "M21,12H15"
        )
    }

    val StarFilled: ImageVector by lazy {
        filledIcon(
            "StarFilled",
            "M12,2L15.09,8.26L22,9.27L17,14.14L18.18,21.02L12,17.77L5.82,21.02L7,14.14L2,9.27L8.91,8.26L12,2Z"
        )
    }
}
