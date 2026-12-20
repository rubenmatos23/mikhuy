package com.crazyapps.mikhuy.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Icons ported from the SVGs in the design mockups (docs/design, 24×24 viewport). Tint them with Icon(tint = …). */
object MikhuyIcons {

    val Settings: ImageVector = strokeIcon(
        "Settings", 1.8f,
        circle(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )

    val Close: ImageVector = strokeIcon("Close", 2.2f, "M6 6l12 12M18 6L6 18")

    val Back: ImageVector = strokeIcon("Back", 2.4f, "M15 18l-6-6 6-6")

    val Photo: ImageVector = strokeIcon(
        "Photo", 1.5f,
        "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        circle(9f, 10f, 2f),
        "M21 17l-5-5-9 8",
    )

    val Camera: ImageVector = strokeIcon(
        "Camera", 2f,
        "M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z",
        circle(12f, 13f, 4f),
    )

    val Play: ImageVector = ImageVector.Builder("Play", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString("M7 4.5v15l12-7.5z").toNodes(), fill = SolidColor(Color.Black))
        .build()

    /** Replaces the "✓" character, which neither bundled font contains. */
    val Check: ImageVector = strokeIcon("Check", 3f, "M5 12.5l4.5 4.5L19 7.5")

    // Cooking mode
    val ArrowRight: ImageVector = strokeIcon("ArrowRight", 2.6f, "M5 12h14M13 6l6 6-6 6")

    val ArrowLeft: ImageVector = strokeIcon("ArrowLeft", 2.6f, "M19 12H5M11 6l-6 6 6 6")

    /** Ticked box of the prep instruction. */
    val CheckSquare: ImageVector = strokeIcon(
        "CheckSquare", 2.2f,
        "M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4z",
        "M8 12l3 3 5-6",
    )

    val Lightbulb: ImageVector = strokeIcon(
        "Lightbulb", 2f,
        "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z",
    )

    val Sun: ImageVector = strokeIcon(
        "Sun", 2f,
        circle(12f, 12f, 4f),
        "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4",
    )

    val Target: ImageVector = strokeIcon("Target", 2f, circle(12f, 12f, 9f), circle(12f, 12f, 4f))

    val Star: ImageVector = strokeIcon("Star", 2f, "M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6L3.3 9.3l6.1-.7z")

    // Dish status pill on dish detail (v3.1)
    val StatusStar: ImageVector = strokeIcon("StatusStar", 2f, "M12 3l2.4 5.2 5.6.6-4.2 3.9 1.2 5.6L12 15.6 7 18.3l1.2-5.6L4 8.8l5.6-.6z")

    val StatusCheck: ImageVector = strokeIcon("StatusCheck", 2.6f, "M5 12.5l4.5 4.5L19 7.5")

    val Landscape: ImageVector = strokeIcon(
        "Landscape", 2f,
        "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M3 15l5-5 4 4 3-3 6 6",
    )

    // Settings and passport (v3)
    val ChevronRight: ImageVector = strokeIcon("ChevronRight", 2.4f, "M9 6l6 6-6 6")

    // Score popup (v3)
    val Person: ImageVector = strokeIcon("Person", 2.2f, circle(12f, 8f, 4f), "M4 21c0-4 3.6-6 8-6s8 2 8 6")

    val Lock: ImageVector = strokeIcon("Lock", 2.2f, "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8 11V8a4 4 0 0 1 8 0v3")

    val Clock: ImageVector = strokeIcon("Clock", 2.2f, circle(12f, 12f, 9f), "M12 7v5l3 2")

    /** Dish not cooked yet (passport). */
    val Pot: ImageVector = strokeIcon("Pot", 1.6f, "M4 11h16v4a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5z", "M2 11h20M9 7c0-1.5 1-2 1-3M14 7c0-1.5 1-2 1-3")

    /** Weekly cooking streak: saffron flame with a magenta core. Two colours: draw with Image, not Icon. */
    val Flame: ImageVector = ImageVector.Builder("Flame", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            PathParser().parsePathString(
                "M12 2c.6 3.2 2.6 5 4.2 7 1.3 1.7 2.3 3.5 2.3 5.8A6.5 6.5 0 0 1 12 21.5a6.5 6.5 0 0 1-6.5-6.7c0-2.4 1.2-4.2 2.6-5.6.2 1.6.9 2.8 2 3.4C10.3 9 10.5 5.2 12 2z",
            ).toNodes(),
            fill = SolidColor(Color(0xFFFFB627)),
        )
        .addPath(
            PathParser().parsePathString(
                "M12 12.5c.9 1.3 2.5 2.4 2.5 4.4a2.5 2.5 0 0 1-5 0c0-1.5.9-2.4 1.6-3.2.1.7.4 1.1.9 1.3 0-1 0-1.7 0-2.5z",
            ).toNodes(),
            fill = SolidColor(Color(0xFFFF4F79)),
        )
        .build()

    // Login
    val Globe: ImageVector = strokeIcon(
        "Globe", 2f,
        circle(12f, 12f, 9f),
        "M3 12h18M12 3c2.5 3 2.5 15 0 18M12 3c-2.5 3-2.5 15 0 18",
    )

    /**
     * Google's "G" with the paths and colors of its sign-in button code
     * (developers.google.com/identity/branding-guidelines). Draw it with Image, never tinted.
     */
    val GoogleLogo: ImageVector = ImageVector.Builder("Google", 20.dp, 20.dp, 48f, 48f).apply {
        for ((color, path) in listOf(
            0xFFEA4335 to "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z",
            0xFF4285F4 to "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z",
            0xFFFBBC05 to "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z",
            0xFF34A853 to "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z",
        )) {
            addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color(color)))
        }
    }.build()

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun strokeIcon(name: String, strokeWidth: Float, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
