package com.novelrealm.mobile.feature.forge.frame

import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeStage
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.panel.BlankTiles
import com.novelrealm.mobile.feature.forge.stage.pressedCard
import com.novelrealm.mobile.feature.forge.tile.CardTiles
import com.novelrealm.mobile.feature.forge.view.ForgeView
import com.novelrealm.mobile.feature.forge.view.TextPage
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ForgeLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theSizeSliderTracksTheHandleUntilTheGestureEnds() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val tools = ForgeUiState(passage, object : CardTiles by unusedApi() {}, ForgeView().paged(TextPage.SIZE),
            work = CardWork(CardDraft(CardRecipe())), stage = ForgeStage(pressedCard(passage.original)))
        val live = mutableStateOf(tools)

        compose.setContent {
            NovelRealmTheme { ForgeLayout(tools.copy(live = { live.value }), {}, {}, ForgeOpening.Open) }
        }

        compose.runOnIdle { live.value = tools.copy(preview = LookEdit.Level(CardLevel.SIZE, 1.25f)) }

        compose.onNodeWithContentDescription("Size").assertRangeInfoEquals(ProgressBarRangeInfo(1.25f, 0.5f..1.5f))
    }

    @Test
    fun theKeptPictureOfACardHoldsItsPlaceUntilTheCardIsDrawn() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val print = createBitmap(108, 135).apply { eraseColor(Color.RED) }.asImageBitmap()
        val state = ForgeUiState(passage, object : CardTiles by unusedApi() {}, ForgeView().paged(TextPage.SIZE),
            work = CardWork(CardDraft(CardRecipe())), stage = ForgeStage().awaiting(print))

        compose.setContent { NovelRealmTheme { ForgeLayout(state, {}, {}, ForgeOpening.Open) } }

        val card = compose.onNodeWithContentDescription("Your card: At sea").captureToImage().asAndroidBitmap()

        assertEquals(Color.RED, card[card.width / 2, card.height / 2])
    }

    @Test
    fun theKeptPictureNeverPassesForACardThatCouldNotBeDrawn() {
        val print = ImageBitmap(1, 1)
        val waiting = ForgeStage().awaiting(print)

        assertEquals(print, waiting.image)
        assertNull(waiting.drawn(null).image)
        assertNull(waiting.drawn(null).awaiting(print).image)
    }

    @Test
    fun aCardWithAPanoramicPictureCanBeShownAlone() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val recipe = CardRecipe(CardLook(ground = CardGround.COVER))
        val card = pressedCard(passage.original, recipe)
        val panorama = card.pictures.copy(bitmap = createBitmap(1920, 32))
        val view = ForgeView().paged(TextPage.SIZE).aloneOnScreen()
        val state = ForgeUiState(passage, unusedApi(), view,
            work = CardWork(CardDraft(recipe)), stage = ForgeStage(card.copy(pictures = panorama)))

        compose.setContent { NovelRealmTheme { ForgeLayout(state, {}, {}, ForgeOpening.Open) } }

        compose.onNodeWithContentDescription("Your card: At sea").assertIsDisplayed()
    }

    @Test
    fun theButtonsOfACardAloneComeOnceTheToolsHaveLeftAndGoAtOnce() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val tools = ForgeUiState(passage, object : CardTiles by unusedApi() {}, ForgeView().paged(TextPage.SIZE),
            work = CardWork(CardDraft(CardRecipe())), stage = ForgeStage(pressedCard(passage.original)))
        val state = mutableStateOf(tools)
        val tool = compose.onNodeWithContentDescription("Size")
        val share = compose.onNodeWithText("Share")

        compose.setContent { NovelRealmTheme { ForgeLayout(state.value, {}, {}, ForgeOpening.Open) } }
        compose.mainClock.autoAdvance = false

        compose.runOnIdle { state.value = tools.copy(view = tools.view.aloneOnScreen()) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        tool.assertIsDisplayed()
        share.assertIsNotDisplayed()
        compose.mainClock.advanceTimeBy(400)
        tool.assertIsNotDisplayed()
        share.assertIsDisplayed()

        compose.runOnIdle { state.value = tools }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(50)
        share.assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-rFR-w320dp-h568dp-xhdpi")
    fun theCloseAndUndoTargetsAreSeparateWithLargeLetters() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val draft = CardDraft(CardRecipe())
        val state = ForgeUiState(passage, BlankTiles, work = CardWork(draft, past = listOf(draft)))

        showWithLargeLetters(state)

        val close = compose.onNodeWithContentDescription("Fermer").getUnclippedBoundsInRoot()
        val undo = compose.onNodeWithContentDescription("Annuler").getUnclippedBoundsInRoot()

        assertTrue((undo.left + undo.right - close.left - close.right) / 2 >= 48.dp)
    }

    @Test
    @Config(qualifiers = "fr-rFR-w320dp-h568dp-xhdpi")
    fun theRetryActionIsReachableWithLargeLetters() {
        val passage = CardPassage("At sea", 3, "Dracula", null, 9, "The letter")
        val state = ForgeUiState(passage, BlankTiles, stage = ForgeStage(failed = true))

        showWithLargeLetters(state)

        compose.onNodeWithText("Réessayer").performScrollTo().assertIsDisplayed()
    }

    private fun showWithLargeLetters(state: ForgeUiState) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                NovelRealmTheme { ForgeLayout(state, {}, {}, ForgeOpening.Open) }
            }
        }
    }
}
