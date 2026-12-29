package com.novelrealm.mobile.feature.reader.style

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReaderSettingsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun everyReadingPreferenceCanBeChangedAndResetInsideTheSheet() {
        var preferences by mutableStateOf(ReaderSettings.DEFAULT)
        compose.setContent {
            NovelRealmTheme {
                ReaderSettingsSheet(preferences, { preferences = it(preferences) },
                    onReset = { preferences = ReaderSettings.DEFAULT }, onDismiss = {})
            }
        }

        compose.onNodeWithText(appText(R.string.reader_theme_sepia_label)).performScrollTo().performClick()
        compose.onNodeWithText(appText(R.string.reader_font_serif_label)).performScrollTo().performClick()
        changeSlider(R.string.reader_settings_text_size_label, 22f)
        changeSlider(R.string.reader_settings_line_spacing_label, 2f)
        changeSlider(R.string.reader_settings_paragraph_spacing_label, 1.8f)
        changeSlider(R.string.reader_settings_margins_label, 32f)
        listOf(R.string.reader_settings_justify_label, R.string.reader_settings_keep_screen_on_label,
            R.string.reader_settings_fullscreen_label, R.string.reader_settings_inline_comments_label,
            R.string.reader_settings_paragraph_reactions_label, R.string.reader_settings_inline_quotes_label,
        ).forEach { resourceId ->
            val label = appText(resourceId)
            compose.onNodeWithText(label).performScrollTo().performClick()
        }

        val expected = ReaderSettings(fontSize = 22, lineHeight = 2f, paragraphGap = 1.8f,
            font = ReaderFont.SERIF, justify = true, theme = ReaderTheme.SEPIA, keepScreenOn = false,
            fullscreen = false, margin = 32, inTextComments = false, inTextReactions = false, inTextQuotes = false)
        compose.runOnIdle { assertEquals(expected, preferences) }

        val resetLabel = appText(R.string.reader_settings_reset_label)
        val title = appText(R.string.reader_style_title)
        val reset = compose.onNodeWithText(resetLabel).performScrollTo()
        val sheet = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        assertEquals(sheet.fetchSemanticsNode().boundsInRoot.bottom, reset.fetchSemanticsNode().boundsInRoot.bottom, 1f)
        reset.performClick()
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.runOnIdle { assertEquals(ReaderSettings.DEFAULT, preferences) }
    }

    private fun changeSlider(resourceId: Int, value: Float) {
        val label = appText(resourceId)
        compose.onNodeWithContentDescription(label).performScrollTo().performSemanticsAction(
            SemanticsActions.SetProgress) { it(value) }
    }

    private fun appText(resourceId: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resourceId)
}
