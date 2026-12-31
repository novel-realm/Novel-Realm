package com.novelrealm.mobile.feature.reader.style

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.preference.reader.ReaderFont
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.core.preference.reader.ReaderTheme
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsAction
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsUiState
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
                materialAppearance().ReaderSettingsSheet(ReaderSettingsUiState(preferences), { action ->
                    if (action is ReaderSettingsAction.Update) preferences = action.transform(preferences)

                    if (action == ReaderSettingsAction.Reset) preferences = ReaderSettings.DEFAULT
                }, {})
            }
        }

        compose.onNodeWithText(appText(R.string.reader_theme_sepia_label)).performScrollTo().performClick()
        compose.onNodeWithText(appText(R.string.reader_font_serif_label)).performScrollTo().performClick()
        changeSlider(R.string.reader_settings_text_size_label, 8f)
        changeSlider(R.string.reader_settings_line_spacing_label, 7f)
        changeSlider(R.string.reader_settings_paragraph_spacing_label, 7f)
        changeSlider(R.string.reader_settings_margins_label, 16f)
        listOf(R.string.reader_settings_justify_label, R.string.reader_settings_keep_screen_on_label,
            R.string.reader_settings_fullscreen_label, R.string.reader_settings_volume_label,
            R.string.reader_settings_invert_volume_label, R.string.reader_settings_inline_comments_label,
            R.string.reader_settings_paragraph_reactions_label, R.string.reader_settings_inline_quotes_label,
        ).forEach { resourceId ->
            val label = appText(resourceId)
            findRow(label).performClick()
        }

        val expected = ReaderSettings(fontSize = 22, lineHeight = 2f, paragraphGap = 1.8f,
            font = ReaderFont.SERIF, justify = true, theme = ReaderTheme.SEPIA, keepScreenOn = false,
            fullscreen = false, margin = 32, volumeKeys = true, volumeKeysInverted = true,
            inTextComments = false, inTextReactions = false, inTextQuotes = false)
        compose.runOnIdle { assertEquals(expected, preferences) }

        val resetLabel = appText(R.string.reader_settings_reset_label)
        val title = appText(R.string.reader_style_title)
        val reset = findRow(resetLabel)
        val sheet = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title))
        assertEquals(sheet.fetchSemanticsNode().boundsInRoot.bottom, reset.fetchSemanticsNode().boundsInRoot.bottom, 1f)
        reset.performClick()
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.runOnIdle { assertEquals(ReaderSettings.DEFAULT, preferences) }
    }

    private fun findRow(label: String) = compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        .let { compose.onNodeWithText(label).performScrollTo() }

    private fun changeSlider(resourceId: Int, value: Float) {
        val label = appText(resourceId)
        findRow(label)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and
            hasParent(hasAnyDescendant(hasText(label)))).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
    }

    private fun appText(resourceId: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resourceId)
}
