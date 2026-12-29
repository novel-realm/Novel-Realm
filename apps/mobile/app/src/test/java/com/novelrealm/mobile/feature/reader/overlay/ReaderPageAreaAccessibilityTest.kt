package com.novelrealm.mobile.feature.reader.overlay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReaderPageAreaAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    private val screen = screenState(listOf("A sentence."))

    @Test
    fun theSpokenActionClosesTheCardBeforeItOffersToShowTheBars() {
        screen.quote.openCard(KeptQuote(1, "sentence", QuoteRange.inBlock(0, 2, 10)))
        compose.setContent { Box(Modifier.fillMaxSize().readerEscape(screen).readerPageControls(screen)) }

        action(R.string.common_close).performSemanticsAction(SemanticsActions.OnClick)
        assertNull(screen.quoteCard)
        assertFalse(screen.barsShown)

        action(R.string.reader_bar_show_controls_description).performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(screen.barsShown)
        action(R.string.reader_bar_hide_controls_description).performSemanticsAction(SemanticsActions.OnClick)
        assertFalse(screen.barsShown)
    }

    @Test
    fun pressingEnterAndSpaceOnTheFocusedPageTogglesTheBarsOncePerPress() {
        compose.setContent { Box(Modifier.fillMaxSize().readerEscape(screen).readerPageControls(screen)) }

        action(R.string.reader_bar_show_controls_description).performSemanticsAction(SemanticsActions.RequestFocus)
            .performKeyInput { pressKey(Key.Enter) }
        assertTrue(screen.barsShown)

        action(R.string.reader_bar_hide_controls_description).performKeyInput { pressKey(Key.Spacebar) }
        assertFalse(screen.barsShown)
    }

    @Test
    fun afterResizingWithSettingsOpenEscapeCanDismissTheUncoveredBars() {
        screen.chrome.showBars()
        screen.chrome.toggleSettings()
        compose.setContent { Box(Modifier.fillMaxSize().readerEscape(screen).readerPageControls(screen)) }

        compose.runOnIdle { screen.chrome.closeSettings() }
        action(R.string.reader_bar_hide_controls_description).performKeyInput { pressKey(Key.Escape) }

        assertFalse(screen.barsShown)
    }

    @Test
    fun escapeFromThePageClosesOnlyTheVisibleControl() {
        screen.quote.openCard(KeptQuote(1, "sentence", QuoteRange.inBlock(0, 2, 10)))
        compose.setContent { Box(Modifier.fillMaxSize().readerEscape(screen).readerPageControls(screen)) }

        action(R.string.common_close).performKeyInput { pressKey(Key.Escape) }
        assertNull(screen.quoteCard)
        assertFalse(screen.barsShown)

        compose.runOnIdle { screen.quote.selectParagraph(0) }
        action(R.string.common_close).performKeyInput { pressKey(Key.Escape) }
        assertFalse(screen.quote.active)

        compose.runOnIdle { screen.chrome.showBars() }
        action(R.string.reader_bar_hide_controls_description).performKeyInput { pressKey(Key.Escape) }
        assertFalse(screen.barsShown)
    }

    private fun action(label: Int) = compose.onNodeWithContentDescription(
        RuntimeEnvironment.getApplication().getString(label),
    )
}
