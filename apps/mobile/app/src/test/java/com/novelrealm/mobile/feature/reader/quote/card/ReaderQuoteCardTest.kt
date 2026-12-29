package com.novelrealm.mobile.feature.reader.quote.card

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ReaderQuoteCardTest {
    @get:Rule val screen = ScreenshotRule()

    private val content = QuoteCardContent(null, "The train\n\nleft at dusk.", fresh = true)
    private val calls = mutableListOf<String>()
    private val actions = QuoteCardActions({ calls += "remove" }, { calls += "customize" }, { calls += "share" },
        { calls += "close" })

    @Test
    @Config(qualifiers = "fr-rFR-w568dp-h320dp-land-xhdpi")
    fun landscapeLeavesRoomForTheSelectedLineAboveAllThreeLargeActions() {
        val quote = content.copy(text = "The train left at dusk. ".repeat(12), fresh = false)

        screen.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                ReaderQuoteCard(quote, actions, Modifier.heightIn(max = 296.dp))
            }
        }

        with(screen.compose) {
            listOf("Supprimer", "Personnaliser", "Partager").forEach {
                onNodeWithText(it).assertIsDisplayed().assertHeightIsAtLeast(NrSize.touch)
            }

            val limit = 296.dp - NrSize.touch - NrReadingGeometry.quoteLineGap

            assertTrue(onNodeWithText("Partager").getBoundsInRoot().bottom <= limit)
        }
    }

    @Test
    @Config(qualifiers = "fr-rFR-w1280dp-h800dp-land-mdpi")
    fun theReaderCardUsesTheSheetWidthOnAWidePage() {
        screen.show { ReaderQuoteCard(content, actions, Modifier.testTag("card")) }

        screen.compose.onNodeWithTag("card").assertWidthIsEqualTo(NrLayout.sheetWidth)
    }

    @Test
    fun keyboardFocusMovesIntoTheCardAndStaysOnItsActions() {
        lateinit var modes: InputModeManager
        screen.show {
            modes = LocalInputModeManager.current
            Column {
                Box(Modifier.size(NrSize.touch).focusable())
                ReaderQuoteCard(content, actions)
            }
        }

        with(screen.compose) {
            runOnIdle { modes.requestInputMode(InputMode.Keyboard) }
            onNodeWithText("Annuler").assertIsFocused().performKeyInput { pressKey(Key.Tab) }
            onNodeWithText("Personnaliser").assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithText("Partager").assertIsFocused().performKeyInput { pressKey(Key.Tab) }
            onNodeWithText("Partager").assertIsFocused()
        }
    }

    @Test
    fun theNewQuoteHasThreeButtonsAndCanBeDismissedWithoutADrag() {
        screen.show { ReaderQuoteCard(content, actions) }

        with(screen.compose) {
            onNodeWithText("Annuler").assertHeightIsAtLeast(NrSize.touch).performClick()
            onNodeWithText("Personnaliser").performClick()
            onNodeWithText("Partager").performClick()
            onNodeWithText("The train left at dusk.").assertIsFocused().performSemanticsAction(SemanticsActions.Dismiss)
            onNodeWithText("Supprimer").assertDoesNotExist()
        }

        assertEquals(listOf("remove", "customize", "share", "close"), calls)
    }

    private fun showTheCardToPull() = screen.show {
        ReaderQuoteCard(content, actions, Modifier.pullQuoteCard(NrMotion.Full, open = true) { calls += "pulled" })
    }

    private fun centerOf(words: String) =
        screen.compose.onNodeWithText(words).fetchSemanticsNode().boundsInRoot.center

    @Test
    fun aLongPullPutsTheCardAwayAndPressesNothing() {
        showTheCardToPull()

        val finger = centerOf("The train left at dusk.")

        screen.compose.onRoot().performTouchInput {
            down(finger)
            moveBy(Offset(0f, NrSize.touch.toPx() * 2))
            up()
        }

        screen.compose.runOnIdle { assertEquals(listOf("pulled"), calls) }
    }

    @Test
    fun aSecondFingerOnUndoDuringAPullDoesNotDeleteTheQuote() {
        showTheCardToPull()

        with(screen.compose) {
            val undo = centerOf("Annuler")
            val finger = centerOf("The train left at dusk.")

            onRoot().performTouchInput {
                down(0, finger)
                moveBy(0, Offset(0f, NrSize.touch.toPx() / 3))
                down(1, undo)
                up(1)
                moveTo(0, finger)
                up(0)
            }

            waitForIdle()
        }

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun anOlderQuoteOffersDeleteEvenWithDoubleSizedWordsAndNoCover() {
        screen.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                ReaderQuoteCard(content.copy(fresh = false), actions)
            }
        }

        with(screen.compose) {
            onNodeWithText("Annuler").assertDoesNotExist()
            onNodeWithText("Supprimer").assertIsDisplayed().performClick()
            onNodeWithText("Personnaliser").assertIsDisplayed()
            onNodeWithText("Partager").assertIsDisplayed()
        }

        assertEquals(listOf("remove"), calls)
    }
}
