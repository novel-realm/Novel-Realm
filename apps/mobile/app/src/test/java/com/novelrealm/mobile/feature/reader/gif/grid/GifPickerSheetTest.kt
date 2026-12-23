package com.novelrealm.mobile.feature.reader.gif.grid

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerAction
import com.novelrealm.mobile.feature.reader.gif.picker.GifPickerUiState
import com.novelrealm.mobile.feature.reader.gif.picker.GifShelf
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val appearance = NrAppearance(dark = false, motion = NrMotion.Full)
private val CAT = gif(id = "cat", url = "https://gif/cat.gif")
private const val PAST_THE_LONG_PRESS_MILLIS = 100L

/** The chips of the GIF picker and the pager of their shelves under them, moved by a swipe or by a tap. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class GifPickerSheetTest {
    @get:Rule val compose = createComposeRule()

    private val asked = mutableListOf<GifShelf>()
    private val state = mutableStateOf(GifPickerUiState())

    /** Stands for the view model: a shelf asked for becomes the shelf shown, and empties the field. */
    private val onAction: (GifPickerAction) -> Unit = { action ->
        if (action is GifPickerAction.SelectShelf) {
            asked += action.shelf
            state.value = state.value.copy(query = "", shelf = action.shelf)
        }
    }

    @Test
    fun aSwipeSelectsTheNextChipAndAsksForItsShelfOnceThePagerSettles() {
        show(GifPickerUiState())

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(listOf(GifShelf.FAVORITES), asked)
        chip(GifShelf.FAVORITES).assertIsSelected()
    }

    @Test
    fun rightToLeftTheNextShelfLiesUnderASwipeToTheRight() {
        show(GifPickerUiState(), LayoutDirection.Rtl)

        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertEquals(listOf(GifShelf.FAVORITES), asked)
        chip(GifShelf.FAVORITES).assertIsSelected()
    }

    @Test
    fun aTapOnAChipMovesThePagerAndAsksOnlyForTheShelfItStopsOn() {
        show(GifPickerUiState())

        chip(GifShelf.NO).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf(GifShelf.NO), asked)
        chip(GifShelf.NO).assertIsSelected()
    }

    @Test
    fun whileTheReaderTypesAChipAsksForItsShelfOnceAndThePagesComeBackOnIt() {
        show(GifPickerUiState(query = "cat"))

        chip(GifShelf.LOL).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf(GifShelf.LOL), asked)
        chip(GifShelf.LOL).assertIsSelected()
    }

    @Test
    fun thePagesFollowTheShelfTheViewModelMovesToWithoutAskingForIt() {
        show(GifPickerUiState(shelf = GifShelf.SAD))

        compose.runOnIdle { state.value = GifPickerUiState() }
        compose.waitForIdle()

        assertEquals(emptyList<GifShelf>(), asked)
        chip(GifShelf.TRENDING).assertIsSelected()
    }

    @Test
    fun aLongPressThatDriftsALittleSidewaysStillLiftsTheGifAndItsFingerLeavesThePagesStill() {
        show(GifPickerUiState(results = listOf(CAT)))

        val tile = compose.onNodeWithContentDescription(text(R.string.reader_gif_description, 1))

        tile.performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop / 2, 0f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + PAST_THE_LONG_PRESS_MILLIS)
        }

        compose.waitForIdle()

        assertTrue(compose.onAllNodesWithText(text(R.string.reader_gif_send_description)).fetchSemanticsNodes()
            .isNotEmpty())

        tile.performTouchInput {
            moveBy(Offset(-width / 2f, 0f))
            up()
        }

        compose.waitForIdle()

        assertEquals(emptyList<GifShelf>(), asked)
        chip(GifShelf.TRENDING).assertIsSelected()
    }

    private fun show(initial: GifPickerUiState, direction: LayoutDirection = LayoutDirection.Ltr) {
        state.value = initial

        compose.setContent {
            NovelRealmTheme(appearance) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    GifPickerSheet(state.value, onAction)
                }
            }
        }
    }

    private fun chip(shelf: GifShelf): SemanticsNodeInteraction =
        compose.onNodeWithContentDescription(text(shelf.label))

    private fun text(id: Int, vararg arguments: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *arguments)
}
