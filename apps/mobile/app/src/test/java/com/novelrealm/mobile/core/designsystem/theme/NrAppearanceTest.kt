package com.novelrealm.mobile.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.buttonPalette
import com.novelrealm.mobile.core.designsystem.button.dangerIconPalette
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.colorscheme.system.fixedColorScheme
import com.novelrealm.mobile.core.designsystem.colorscheme.system.room
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class NrAppearanceTest(private val dark: Boolean) {
    private val appearance = NrAppearance(dark, NrMotion.Full)
    private val colors = appearance.colors

    @Test
    fun labelsOnFillsAndNeutralSurfacesMeetTextContrast() {
        with(colors) {
            assertContrast(onAccentFill, accentFill)
            assertContrast(accentInk, accentSoft)
            listOf(canvas, surface, surfaceRaised, surfaceSubtle).forEach { background ->
                assertContrast(accentInk, background)
                assertContrast(ink, background)
                assertContrast(outlineStrong, background, minimum = 3f)
            }

            assertContrast(inkMuted, surface)
            assertContrast(inkMuted, canvas)
            assertContrast(inkOnSubtle, surfaceSubtle)
        }
    }

    @Test
    fun statusPairsAndMaterialControlsUseLegibleInk() {
        with(colors) {
            assertContrast(successInk, successSurface)
            assertContrast(warningInk, warningSurface)
            assertContrast(dangerInk, dangerSurface)
            assertContrast(onDanger, dangerInk)
        }

        val scheme = fixedColorScheme(ThemePalette.DEFAULT, dark)
        assertEquals(colors.surfaceRaised, scheme.surfaceContainerHigh)
        assertEquals(colors.accentInk, scheme.primary)
        assertContrast(scheme.onPrimary, scheme.primary)
        assertContrast(scheme.onPrimaryContainer, scheme.primaryContainer)
    }

    @Test
    fun hoverAndPressKeepEveryEnabledButtonLabelReadable() {
        val scheme = fixedColorScheme(ThemePalette.DEFAULT, dark)
        val buttons = NrButtonKind.entries.map { scheme.buttonPalette(it) } + scheme.dangerIconPalette()

        for ((container, ink) in buttons) {
            for (surface in listOf(colors.canvas, colors.surface, colors.surfaceSubtle)) {
                val fill = container.compositeOver(surface)

                for (opacity in listOf(0f, NrSharedTokens.Opacity.hover, NrSharedTokens.Opacity.pressed)) {
                    assertContrast(ink, ink.copy(alpha = opacity).compositeOver(fill))
                }
            }
        }
    }

    @Test
    fun theDarkRoomTakesItsInkFromTheDarkSideOfEachThemeEvenAfterALightThemeResolvedIt() {
        for (theme in ThemePalette.entries) {
            val light = NrAppearance(false, NrMotion.Full, PaletteOptions(theme))
            val room = light.resolved(fixedColorScheme(theme, false)).inTheDark()
            val scheme = fixedColorScheme(theme, true)

            assertEquals(scheme.onSurface to scheme.onSurfaceVariant, room.colors.ink to room.colors.inkMuted)
        }
    }

    @Test
    fun whatIsChosenInADarkRoomReadsInEveryTheme() {
        for (theme in ThemePalette.entries) {
            val scheme = fixedColorScheme(theme, dark = true).room()

            assertContrast(scheme.onSecondaryContainer, scheme.secondaryContainer)
            assertContrast(scheme.onSurfaceVariant, scheme.background)
            assertContrast(scheme.primary, scheme.background, minimum = 3f)
        }
    }

    private fun assertContrast(ink: Color, fill: Color, minimum: Float = 4.5f) {
        val light = maxOf(ink.luminance(), fill.luminance())
        val dark = minOf(ink.luminance(), fill.luminance())
        val contrast = (light + 0.05f) / (dark + 0.05f)

        assertTrue("Contrast $contrast on $fill, dark=$dark", contrast >= minimum)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "dark={0}")
        fun modes() = listOf(false, true)
    }
}
