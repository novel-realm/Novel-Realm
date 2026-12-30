package com.novelrealm.mobile.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private const val VIEWPORT = 24f
private const val STROKE = 2f

/** The glyphs the Material set lacks, drawn on its 24 grid with its 2 stroke, tinted like any icon. */
object NrGlyphs {
    val Novel: ImageVector by lazy {
        val outline = "M21 5c-1.11-.35-2.33-.5-3.5-.5-1.95 0-4.05.4-5.5 1.5-1.45-1.1-3.55-1.5-5.5-1.5" +
            "S2.45 4.9 1 6v14.65c0 .25.25.5.5.5.1 0 .15-.05.25-.05C3.1 20.45 5.05 20 6.5 20" +
            "c1.95 0 4.05.4 5.5 1.5 1.35-.85 3.8-1.5 5.5-1.5 1.65 0 3.35.3 4.75 1.05" +
            ".1.05.15.05.25.05.25 0 .5-.25.5-.5V6c-.6-.45-1.25-.75-2-1z"
        val pages = "M3 18.5V7c1.1-.35 2.3-.5 3.5-.5 1.34 0 3.13.41 4.5.99v11.5" +
            "C9.63 18.41 7.84 18 6.5 18c-1.2 0-2.4.15-3.5.5zm18 0c-1.1-.35-2.3-.5-3.5-.5" +
            "-1.34 0-3.13.41-4.5.99V7.49c1.37-.59 3.16-.99 4.5-.99 1.2 0 2.4.15 3.5.5v11.5z"

        filledGlyph("Novel", outline + pages)
    }

    /** A card before another, for what dresses a quote. */
    val QuoteCard: ImageVector by lazy {
        val behind = "M2.53 19.65l1.34.56v-9.03l-2.43 5.86c-.41 1.02.08 2.19 1.09 2.61z"
        val before = "m19.5-3.7L17.07 3.98c-.31-.75-1.04-1.21-1.81-1.23-.26 0-.53.04-.79.15L7.1 5.95" +
            "c-.75.31-1.21 1.03-1.23 1.8-.01.27.04.54.15.8l4.96 11.97c.31.76 1.05 1.22 1.83 1.23.26 0 .52-.05.77-.15" +
            "l7.36-3.05c1.02-.42 1.51-1.59 1.09-2.6zm-9.2 3.8L7.87 7.79l7.35-3.04h.01l4.95 11.95-7.35 3.05z"

        filledGlyph("QuoteCard", behind + before)
    }

    /** What was changed, back as it was. */
    val Restore: ImageVector by lazy {
        val turn = "M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7" +
            "c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.95 8.95 0 0 0 13 21a9 9 0 0 0 0-18z"

        filledGlyph("Restore", turn)
    }

    val AlertsOn by lazy { bell("AlertsOn", "M15.2 6.6l2.1 2.1 4-4.4") }
    val AlertsOff by lazy { bell("AlertsOff", "M18.3 3.2v6M15.3 6.2h6") }

    private fun bell(name: String, mark: String) = strokeGlyph(name,
        "M13 4.1A6 6 0 0 0 6 10v4l-2 3h16l-2-3v-1.6", "M9.4 17a2.6 2.6 0 0 0 5.2 0", mark)

    /** An envelope with a plus, the button that starts a conversation. */
    val NewMessage: ImageVector by lazy {
        strokeGlyph("NewMessage", "M21 12.5V18a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h8",
            "M3 7l9 6 4-2.7", "M19 2v6M16 5h6")
    }

    /** One step back: an arrow that turns round. It mirrors with the language, as [Redo] does. */
    val Undo: ImageVector by lazy {
        strokeGlyph("Undo", "M8.5 5 4 9.5 8.5 14M4.5 9.5H14a5 5 0 0 1 0 10H9.5", mirrored = true)
    }

    val Redo: ImageVector by lazy {
        strokeGlyph("Redo", "M15.5 5 20 9.5 15.5 14M19.5 9.5H10a5 5 0 0 0 0 10h4.5", mirrored = true)
    }
}

private fun filledGlyph(name: String, path: String): ImageVector =
    ImageVector.Builder(name, VIEWPORT.dp, VIEWPORT.dp, VIEWPORT, VIEWPORT)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
        .build()

private fun strokeGlyph(name: String, vararg paths: String, mirrored: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(name, VIEWPORT.dp, VIEWPORT.dp, VIEWPORT, VIEWPORT, autoMirror = mirrored)

    paths.forEach { path ->
        builder.addPath(PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }

    return builder.build()
}
