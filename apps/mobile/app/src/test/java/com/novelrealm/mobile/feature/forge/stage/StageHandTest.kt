package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.carddraw.press.CardMode
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.view.CardPiece
import com.novelrealm.mobile.feature.forge.view.ForgeTab
import com.novelrealm.mobile.feature.forge.view.ForgeView
import com.novelrealm.mobile.feature.forge.view.TextPage
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The card is drawn as wide as its own units, so that a point of the screen is a point of the card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class StageHandTest : StageHandFixtureTest() {
    @Test
    fun aTouchShowsTheCardAloneAndASecondBringsTheToolsBack() {
        touch(word(1))
        assertTrue(view.alone)

        touch(word(1))
        assertEquals(ForgeView(), view)
    }

    @Test
    fun anImmediateTouchBesideTheCardIsIgnoredButOneOnItBringsTheToolsBack() {
        touch(word(1))
        touch(Offset(10f, -40f))
        assertTrue(view.alone)

        touch(word(1))
        assertEquals(ForgeView(), view)
    }

    @Test
    fun onlyAnOutsideTapAfterFourHundredMillisecondsEndsThePreview() {
        val beside = Offset(10f, -40f)

        hand.press(word(1))
        hand.lift(100)
        hand.press(beside)
        hand.lift(500)
        assertTrue(view.alone)

        hand.press(beside)
        hand.lift(501)
        assertEquals(ForgeView(), view)
    }

    @Test
    fun aSlideOnThePreviewReturnsToTheToolsButAPinchDoesNot() {
        touch(word(1))
        hand.press(word(0))
        hand.pinch(80f)
        hand.lift()
        assertTrue(view.alone)

        hand.press(word(0))
        hand.slide(word(1))
        hand.lift()

        assertEquals(ForgeView(), view)
        assertTrue(edits().isEmpty())
    }

    @Test
    fun theWordsFollowTheFingerAndAreOneEditWhenItLeaves() {
        hand.press(word(1))
        hand.slide(word(1) + Offset(60f, 30f))
        hand.slide(word(1) + Offset(90f, 40f))

        assertEquals(Offset(90f, 40f), hand.drag?.shift)
        assertEquals(CardPiece.TEXT, view.held)

        hand.lift()

        assertEquals(listOf(SceneEdit.Move(CardMoves(textX = 90, textY = 40))), edits())
    }

    @Test
    fun draggingPastThePrintLimitReleasesTheWordsWithoutWaitingForANewImage() {
        val moves = CardMoves(textX = 1080)
        card = pressedCard(sentence, card.recipe.copy(moved = moves))

        val start = word(1)

        hand.press(start)
        hand.slide(start + Offset(45f, 0f))
        hand.lift()

        assertNull(hand.drag)
        assertEquals(listOf(SceneEdit.Move(moves)), edits())
    }

    @Test
    fun coincidentPointersWaitForADistanceBeforeZoomingThePicture() {
        card = pressedCard(sentence, CardRecipe(CardLook(ground = CardGround.COVER)))
        view = ForgeView().opened(ForgeTab.GROUND)

        hand.press(word(1))
        hand.pinch(0f)
        hand.pinch(0f)
        hand.pinch(100f)
        hand.pinch(125f)
        hand.lift()

        assertEquals(ForgeAction.Preview(SceneEdit.Aim(null, null, 25)), previews().last())
        assertEquals(ForgeAction.Settle, acts.last())
    }

    @Test
    fun theMiddleIsFeltWhenTheWordsComeOntoIt() {
        hand.press(word(1))
        hand.slide(word(1) + Offset(60f, 0f))
        assertEquals(false, hand.drag?.guided)

        hand.slide(word(1) + Offset(9f, 0f))

        assertEquals(true, hand.drag?.guided)
        assertEquals(listOf("centred"), felt)
    }

    @Test
    fun aFingerThatStaysOnAWordTakesThePen() {
        hand.press(word(1))
        hand.hold()

        assertEquals(TextPage.MARK, view.textPage)
        assertEquals(ForgeTab.TEXT, view.tab)
        assertEquals(listOf("held"), felt)

        hand.slide(word(2))
        hand.lift()

        assertEquals(ForgeAction.Preview(WordEdit.Mark(range(1, 2), CardPen.MARKER)), previews().last())
        assertEquals(ForgeAction.Settle, acts.last())
        assertNull(hand.drag)
    }

    @Test
    fun aFingerThatMovedDoesNotTakeThePen() {
        hand.press(word(1))
        hand.slide(word(1) + Offset(60f, 0f))
        hand.hold()

        assertTrue(felt.isEmpty())
    }

    @Test
    fun aSlideOverTheWordsShortensAndATouchDoesNot() {
        view = ForgeView().paged(TextPage.PHRASE)
        card = pressedCard(sentence, card.recipe, CardMode.PHRASE)

        hand.press(word(2))
        hand.slide(word(1))
        hand.lift()

        assertEquals(ForgeAction.Preview(WordEdit.Keep(range(1, 2))), previews().last())

        touch(word(1))
        assertTrue(view.alone)
        assertEquals(ForgeAction.Preview(null), previews().last())
    }

    @Test
    fun theHandleSizesTheWordsThatWearTheRing() {
        view = ForgeView().opened(ForgeTab.TEXT)
        onHandle = true

        val corner = card.sheet.textBox.let { Offset(it.right, it.bottom) }

        hand.press(corner)
        hand.slide(corner + Offset(90f, 60f))
        hand.lift()

        val edit = (previews().last() as ForgeAction.Preview).edit as LookEdit.Level

        assertTrue(edit.value > 1f)
        assertEquals(ForgeAction.Settle, acts.last())
    }

    @Test
    fun thePictureMovesUnderTheFingerOnItsOwnTab() {
        card = pressedCard(sentence, CardRecipe(CardLook(ground = CardGround.COVER)))
        view = ForgeView().opened(ForgeTab.GROUND)

        hand.press(word(1))
        hand.slide(word(1) + Offset(-69f, 0f))
        hand.lift()

        assertEquals(ForgeAction.Preview(SceneEdit.Aim(60, 50, 0)), previews().last())
        assertEquals(ForgeAction.Settle, acts.last())
    }

    @Test
    fun aGestureTheSystemTakesLeavesNothing() {
        hand.press(word(1))
        hand.slide(word(1) + Offset(60f, 0f))
        hand.drop()

        assertNull(hand.drag)
        assertTrue(edits().isEmpty())
    }
}
