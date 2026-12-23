package com.novelrealm.mobile.core.designsystem.colorscheme.system

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorSchemeTest {
    @Test
    fun theDefaultDynamicAndBannerChoicesPrecedeThirteenPairedPalettes() {
        assertEquals(ThemePalette.DEFAULT, ThemePalette.available(dynamic = true).first())
        assertEquals(ThemePalette.MONET, ThemePalette.available(dynamic = true)[1])
        assertEquals(ThemePalette.BANNER, ThemePalette.available(dynamic = true)[2])
        assertFalse(ThemePalette.MONET in ThemePalette.available(dynamic = false))
        assertFalse(ThemePalette.BANNER in ThemePalette.available(dynamic = true, banner = false))
        assertEquals(TachiyomiColorScheme.lightScheme, fixedColorScheme(ThemePalette.BANNER, dark = false))
        assertEquals(TachiyomiColorScheme.darkScheme, fixedColorScheme(ThemePalette.DEFAULT, dark = true))

        val drawn = setOf(ThemePalette.DEFAULT, ThemePalette.MONET, ThemePalette.BANNER)
        val fixed = ThemePalette.entries.filter { it !in drawn }
        assertEquals(13, fixed.size)

        fixed.forEach { theme ->
            val light = fixedColorScheme(theme, false)
            val dark = fixedColorScheme(theme, true)
            assertNotEquals(theme.id, light.background, dark.background)
            assertTrue(theme.id, light.onSurface != light.surface && dark.onSurface != dark.surface)
        }
    }

    @Test
    fun pureBlackKeepsTheAccentAndUsesMihonsSurfaceLevels() {
        val dark = fixedColorScheme(ThemePalette.CATPPUCCIN, true)
        assertEquals(Color(0xFFCBA6F7), dark.primary)
        assertEquals(Color(0xFF8839EF), fixedColorScheme(ThemePalette.CATPPUCCIN, false).primary)

        val oled = dark.pureBlack(dynamic = false)
        assertEquals(Color.Black, oled.background)
        assertEquals(Color.White, oled.onSurface)
        assertEquals(Color(0xFF0C0C0C), oled.surfaceContainer)
        assertEquals(Color(0xFF131313), oled.surfaceContainerHigh)
        assertEquals(Color(0xFF1B1B1B), oled.surfaceContainerHighest)
        assertEquals(dark.primary, oled.primary)
        assertEquals(dark.surfaceContainer, dark.pureBlack(dynamic = true).surfaceContainer)
    }
}
