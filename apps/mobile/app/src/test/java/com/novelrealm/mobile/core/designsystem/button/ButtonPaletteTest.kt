package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.colorscheme.system.fixedColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

private const val VISIBLE = 2.2f

@RunWith(Parameterized::class)
class ButtonPaletteTest(private val theme: ThemePalette, private val dark: Boolean) {
    private val scheme = fixedColorScheme(theme, dark)

    @Test
    fun aButtonWithoutAFillIsDrawnInAnInkOfTheThemeAsInMihon() {
        val drawn = listOf(NrButtonKind.Text, NrButtonKind.DestructiveText, NrButtonKind.Secondary)
            .map(scheme::buttonPalette)

        assertEquals(List(drawn.size) { Color.Transparent }, drawn.map { it.fill })
        assertEquals(listOf(scheme.primary, scheme.error, scheme.onSurface), drawn.map { it.label })
    }

    /** The palettes are Mihon's as they are, softer than 4.5 for some: this only refuses a label that disappears. */
    @Test
    fun noButtonDisappearsIntoAPageOrADialogOfTheTheme() {
        for (kind in NrButtonKind.entries) {
            val (fill, label) = scheme.buttonPalette(kind)

            for (surface in listOf(scheme.background, scheme.surface, scheme.surfaceContainerHigh)) {
                val contrast = contrast(label, fill.compositeOver(surface))

                assertTrue("$kind reads at $contrast in $theme, dark=$dark", contrast >= VISIBLE)
            }
        }
    }

    private fun contrast(ink: Color, fill: Color): Float {
        val light = maxOf(ink.luminance(), fill.luminance())
        val shade = minOf(ink.luminance(), fill.luminance())

        return (light + 0.05f) / (shade + 0.05f)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}, dark={1}")
        fun themes() = ThemePalette.entries.flatMap { theme -> listOf(false, true).map { arrayOf<Any>(theme, it) } }
    }
}
