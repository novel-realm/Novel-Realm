package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.carddraw.press.CardPart
import com.novelrealm.mobile.core.carddraw.stroke.PenTiles
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardMoves
import com.novelrealm.mobile.core.data.card.recipe.CardPlace
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeShelf
import com.novelrealm.mobile.feature.forge.editor.ForgeStage
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.press.LiftedCard
import com.novelrealm.mobile.feature.forge.press.PressedCard
import com.novelrealm.mobile.feature.forge.stage.pressedCard
import com.novelrealm.mobile.feature.forge.tile.CardTiles
import com.novelrealm.mobile.feature.forge.tile.PenRequest
import com.novelrealm.mobile.feature.forge.tile.TileRequest
import com.novelrealm.mobile.feature.forge.view.ForgeTab
import com.novelrealm.mobile.feature.forge.view.ForgeView
import com.novelrealm.mobile.feature.forge.view.TextPage
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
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
class ForgePanelTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theHelpOfThePensStandsBetweenThemAndTheirColours() {
        show(ForgeView().marking())

        val help = bounds("Touchez un mot sur la carte, ou glissez sur plusieurs.")

        assertTrue(bounds("Feutre").bottom < help.top)
        assertTrue(help.bottom < bounds("Couleur", last = true).top)
    }

    @Test
    fun touchingTheCurrentSideAndHeightResetsEachDrag() {
        val look = CardStyle.GREAT_SKY.look.copy(place = CardPlace.TOP)
        val card = CardRecipe(look, moved = CardMoves(textX = 40, textY = 80))
        val actions = mutableListOf<ForgeAction>()

        show(ForgeView().paged(TextPage.SIZE), card) { actions += it }
        compose.onNodeWithText("Gauche").performClick()
        compose.onNodeWithText("Haut").performClick()

        assertEquals(listOf(ForgeAction.Edit(LookEdit.Align(CardAlign.LEFT)),
            ForgeAction.Edit(LookEdit.Place(CardPlace.TOP))), actions)
    }

    @Test
    fun sizeSideAndHeightKeepTheRoomOfAPageWithoutTiles() {
        show(ForgeView().paged(TextPage.SIZE))

        assertDistance(93.dp, bounds("Taille et place").middle, bounds("Gauche").middle)
        assertDistance(48.dp, bounds("Gauche").middle, bounds("Milieu").middle)
    }

    @Test
    fun theNoteStandsClearOfTheNamesOfTheSignatures() {
        show(ForgeView().opened(ForgeTab.SIGNATURE))

        assertDistance(44.dp, bounds("Centrée").bottom, bounds("Votre mot sur la carte, si vous voulez").middle)
    }

    private fun assertDistance(expected: Dp, from: Dp, to: Dp) = assertEquals(expected.value, (to - from).value, 1.5f)

    private val DpRect.middle: Dp get() = (top + bottom) / 2

    private fun bounds(text: String, last: Boolean = false): DpRect {
        val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true)

        return nodes[if (last) nodes.fetchSemanticsNodes().lastIndex else 0].getUnclippedBoundsInRoot()
    }

    private fun show(view: ForgeView, recipe: CardRecipe = CardRecipe(CardStyle.GREAT_SKY.look),
        onAction: (ForgeAction) -> Unit = {}) {
        val passage = CardPassage("Il remit son chapeau.", 3, "Dracula", null, 9, "The letter")
        val state = ForgeUiState(passage, BlankTiles, view, work = CardWork(CardDraft(recipe)),
            shelf = ForgeShelf(marked = false), stage = ForgeStage(pressedCard(passage.original, recipe)))

        compose.setContent { NovelRealmTheme { ForgePanel(state, onAction) } }
    }
}

internal object BlankTiles : CardTiles {
    override fun ready(request: TileRequest): ImageBitmap? = null

    override suspend fun tile(request: TileRequest): ImageBitmap? = null

    override suspend fun pen(request: PenRequest, pens: PenTiles): ImageBitmap = ImageBitmap(1, 1)

    override suspend fun lift(card: PressedCard, part: CardPart): LiftedCard =
        LiftedCard(ImageBitmap(1, 1), ImageBitmap(1, 1))
}
