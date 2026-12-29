package com.novelrealm.mobile.core.designsystem.themepicker

import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import android.os.Build
import android.view.Window
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.novelrealm.mobile.core.data.chaptertext.ChapterText
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.designsystem.colorscheme.system.PaletteOptions
import com.novelrealm.mobile.core.designsystem.colorscheme.system.ThemePalette
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.sheet.DialogSystemBars
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.feature.reader.chapter.ReaderContent
import com.novelrealm.mobile.feature.reader.chapter.ReaderNavigation
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.style.readerColors
import com.novelrealm.mobile.feature.reader.style.rememberReaderStyle
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class AppThemePickerTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dialogBarsRestoreTheOriginalWindowAfterThemeAndColorChanges() {
        var active by mutableStateOf(false)
        var dark by mutableStateOf(false)
        var color by mutableStateOf<Int?>(null)
        lateinit var window: Window
        compose.setContent {
            Dialog(onDismissRequest = {}) {
                val view = LocalView.current
                SideEffect { window = (view.parent as DialogWindowProvider).window }

                if (active) DialogSystemBars(dark, color)
            }
        }

        fun values(): Triple<Boolean, Boolean, Int> {
            val bars = WindowCompat.getInsetsController(window, window.decorView)

            return Triple(bars.isAppearanceLightStatusBars, bars.isAppearanceLightNavigationBars,
                window.navigationBarColor)
        }

        val original = compose.runOnIdle { values() }
        val sheetColor = compose.runOnIdle {
            window.navigationBarColor = android.graphics.Color.BLUE

            val effectiveColor = window.navigationBarColor
            window.navigationBarColor = original.third

            effectiveColor
        }

        compose.runOnIdle { active = true }
        compose.runOnIdle {
            assertEquals(Triple(true, true, original.third), values())
            dark = true
            color = android.graphics.Color.BLUE
        }

        compose.runOnIdle {
            assertEquals(Triple(false, false, sheetColor), values())
            active = false
        }

        compose.runOnIdle { assertEquals(original, values()) }
    }

    @Test
    fun aPreviewUpdatesMaterialAndLegacyChromeAndPreservesSepiaPaper() {
        var colors = emptyList<Color>()
        compose.setContent {
            var theme by remember { mutableStateOf(ThemePalette.DEFAULT) }
            val choice = PaletteOptions(theme, pureBlack = true)
            NovelRealmTheme(NrAppearance(true, NrMotion.Instant, choice)) {
                val scheme = MaterialTheme.colorScheme
                val tokens = this.colors
                val paper = rememberReaderStyle(ReaderSettings(theme = ReaderTheme.SEPIA))
                SideEffect { colors = listOf(scheme.primary, tokens.accentInk, tokens.canvas, paper.background) }
                Column { AppThemePicker(choice, { theme = it }, Modifier.testTag("themes"), appearance =
                    this@NovelRealmTheme) }
            }
        }

        val themeName = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.kit_theme_catppuccin_label)

        compose.onNodeWithTag("themes").performScrollToNode(hasText(themeName))
        compose.onNodeWithText(themeName).performClick()
        compose.onNodeWithText(themeName).assertIsSelected()

        val violet = Color(0xFFCBA6F7)
        compose.runOnIdle {
            assertEquals(listOf(violet, violet, Color.Black, readerColors(ReaderTheme.SEPIA).first), colors)
        }
    }

    @Test
    fun monetUsesTheCurrentAndroidPaletteInBothModes() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)

        var actual = emptyList<Color>()
        var expected = emptyList<Color>()
        compose.setContent {
            val context = LocalContext.current
            val choice = PaletteOptions(ThemePalette.MONET)
            val values = mutableListOf<Color>()
            NovelRealmTheme(NrAppearance(false, NrMotion.Instant, choice)) {
                values.add(MaterialTheme.colorScheme.primary)
            }

            NovelRealmTheme(NrAppearance(true, NrMotion.Instant, choice)) {
                values.add(MaterialTheme.colorScheme.primary)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SideEffect {
                actual = values.toList()
                expected = listOf(androidx.compose.material3.dynamicLightColorScheme(context).primary,
                    androidx.compose.material3.dynamicDarkColorScheme(context).primary)
            }
        }

        compose.runOnIdle { assertEquals(expected, actual) }
    }

    @Test
    fun theReaderUsesTheAppPaletteForItsBarsAndSettingsAroundSepiaPaper() {
        val paper = ReaderSettings(theme = ReaderTheme.SEPIA, inTextComments = false, inTextReactions = false)
        val chapter = ChapterText(1L, 1L, 1.0, "Les marées", "La mer monte.\n\n".repeat(32))
        val state = ReaderUiState(isLoading = false, chapter = chapter, preferences = paper)
        val theme = PaletteOptions(ThemePalette.NORD, pureBlack = true)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext
        val navigation = ReaderNavigation(onBack = {}, palette = ReactionPalette(), onShareQuote = {},
            attachments = { _, _ -> }, onOpenChapter = {})

        compose.setContent {
            NovelRealmTheme(NrAppearance(true, NrMotion.Instant, theme)) {
                ReaderContent(state, navigation, {}, Modifier.testTag("reader"))
            }
        }

        compose.onNodeWithTag("reader").performClick()

        val settings = resources.getString(R.string.reader_bar_settings_description)
        val controls = compose.onNodeWithContentDescription(settings)
        val reader = compose.onNodeWithTag("reader")
        val viewport = reader.fetchSemanticsNode().boundsInRoot
        val button = controls.fetchSemanticsNode().boundsInRoot
        val pixels = reader.captureToImage().toPixelMap()
        assertEquals(Color.Black, pixels[1, (button.center.y - viewport.top).toInt()])
        assertEquals(readerColors(ReaderTheme.SEPIA).first, pixels[1, pixels.height / 2])

        controls.performClick()

        val title = resources.getString(R.string.reader_style_title)
        val sheet = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        val content = sheet.captureToImage().toPixelMap()
        assertEquals(Color(0xFF131313), content[1, content.height / 2])
    }
}
