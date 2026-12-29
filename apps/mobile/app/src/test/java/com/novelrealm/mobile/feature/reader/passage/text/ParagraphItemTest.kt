package com.novelrealm.mobile.feature.reader.passage.text

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.PageDisplay
import com.novelrealm.mobile.feature.reader.page.chapterQuotes
import com.novelrealm.mobile.feature.reader.page.place
import com.novelrealm.mobile.feature.reader.page.screenState
import com.novelrealm.mobile.feature.reader.quote.kept.KeptQuote
import com.novelrealm.mobile.feature.reader.quote.kept.OpenQuoteCard
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteRange
import com.novelrealm.mobile.feature.reader.quote.selection.rememberParagraphSelection
import com.novelrealm.mobile.feature.reader.style.rememberReaderStyle
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ParagraphItemTest {
    @get:Rule val compose = createComposeRule()
    private val text = "A blue sea and sky."
    private val quotes = chapterQuotes()
    private val screen = screenState(listOf(text), quotes)
    private val show = mutableStateOf(true)
    private val focused = mutableStateOf(true)
    private val window = object : WindowInfo {
        override val isWindowFocused get() = focused.value
    }

    @Test
    fun eachUnderlinedQuoteCanBeOpenedByNameWhileThePageAcceptsQuoteTouches() {
        val first = KeptQuote(1, "blue sea", QuoteRange.inBlock(0, 2, 10))
        val second = KeptQuote(2, "sea and sky", QuoteRange.inBlock(0, 7, 18))

        quotes.place(first, second)
        showParagraph()

        val offered = actions()

        assertEquals(2, offered.size)
        assertTrue(offered.first().label.contains(first.text))
        assertTrue(offered.last().label.contains(second.text))
        compose.runOnIdle { offered.last().action() }
        assertEquals(OpenQuoteCard(second), screen.quoteCard)
        assertTrue(actions().isEmpty())

        screen.quote.closeCard()
        compose.onNodeWithText(text).assertIsFocused()
        screen.chrome.showBars()
        assertTrue(actions().isEmpty())

        screen.chrome.hideBars()
        quotes.place(second)
        assertFalse(compose.runOnIdle { offered.first().action() })
        assertEquals(1, actions().size)

        show.value = false
        assertTrue(actions().isEmpty())
    }

    @Test
    fun dismissingANewQuoteReturnsTheScreenReaderToTheStartOfItsPassage() {
        val manager = RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)
        val card = KeptQuote(1, text, QuoteRange.inBlock(0, 0, text.length))

        shadowOf(manager).setTouchExplorationEnabled(true)
        quotes.value = quotes.value.withCard(card, fresh = true)
        showParagraph()

        compose.runOnIdle { screen.quote.closeCard() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(text).assertIsFocused()
    }

    @Test
    fun sharingAnUnderlinedQuoteWaitsForTheReaderWindowBeforeRestoringFocus() {
        val manager = RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)

        shadowOf(manager).setTouchExplorationEnabled(true)
        quotes.place(KeptQuote(1, text, QuoteRange.inBlock(0, 0, text.length)))
        showParagraph()

        val quote = actions().single()

        compose.runOnIdle { quote.action() }
        compose.runOnIdle { screen.quote.closeCard() }
        compose.waitForIdle()
        focused.value = false
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(text).assertIsNotFocused()

        focused.value = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(text).assertIsFocused()
    }

    private fun showParagraph() {
        compose.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                NovelRealmTheme {
                    val display = PageDisplay(rememberReaderStyle(ReaderSettings.DEFAULT), true, true,
                        Community.READY, show.value)
                    val selection = rememberParagraphSelection(screen, 0)

                    ParagraphItem(ParagraphContent(0, text, selection, null, null), display,
                        rememberParagraphReactionsState(true)) {}
                }
            }
        }
    }

    @Test
    fun enterOnAParagraphOpensItsThreadOrSelectsItWhenCommentsAreHidden() {
        var opened = 0
        lateinit var modes: InputModeManager
        compose.setContent {
            modes = LocalInputModeManager.current
            NovelRealmTheme {
                val display = PageDisplay(rememberReaderStyle(ReaderSettings.DEFAULT), show.value, true,
                    Community.READY, true)
                val selection = rememberParagraphSelection(screen, 0)

                ParagraphItem(ParagraphContent(0, text, selection, null, null), display,
                    rememberParagraphReactionsState(true)) { opened++ }
            }
        }

        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }

        val paragraph = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.RequestFocus)

        paragraph.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, opened)
        assertFalse(screen.quote.active)

        show.value = false
        paragraph.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, opened)
        assertEquals(QuoteRange.inBlock(0, 0, text.length), screen.quote.range)
    }

    private fun actions() = compose.onNodeWithText(text).fetchSemanticsNode().config
        .getOrNull(SemanticsActions.CustomActions).orEmpty()
}
