package com.novelrealm.mobile.feature.forge.stage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardPen
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.palette.NrHsv
import com.novelrealm.mobile.feature.forge.edit.CardTint
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.edit.WordEdit
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeStage
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tile.CardTiles
import com.novelrealm.mobile.feature.forge.view.ForgeLayer
import com.novelrealm.mobile.feature.forge.view.ForgeTab
import com.novelrealm.mobile.feature.forge.view.ForgeView
import com.novelrealm.mobile.feature.forge.view.TextPage
import com.novelrealm.mobile.feature.forge.words.WordTargets
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
class StageSemanticsTest {
    @get:Rule val compose = createComposeRule()

    private val background = ForgeView().opened(ForgeTab.GROUND)
    private lateinit var modes: InputModeManager
    private val actions = mutableListOf<ForgeAction>()

    @Test
    fun aScreenReaderCanMoveAndZoomThePictureFromItsCurrentCrop() {
        val recipe = CardRecipe(CardLook(ground = CardGround.COVER), picture = CardPicture(panX = 20, zoom = 25))
        val choices = show(recipe).fetchSemanticsNode().config[SemanticsActions.CustomActions]

        assertEquals(listOf("Move up", "Move down", "Move left", "Move right", "Enlarge", "Reduce"),
            choices.map { it.label })

        compose.runOnIdle {
            choices.single { it.label == "Move right" }.action()
            choices.single { it.label == "Enlarge" }.action()
        }

        assertEquals(listOf(SceneEdit.Aim(12, 50, 25), SceneEdit.Aim(20, null, 38)),
            actions.filterIsInstance<ForgeAction.Edit>().map { it.edit })
    }

    @Test
    fun aPlainBackgroundHasNoPictureActions() {
        val card = show(CardRecipe(CardLook(ground = CardGround.PLAIN)))

        assertTrue(card.fetchSemanticsNode().config[SemanticsActions.CustomActions].isEmpty())
    }

    @Test
    fun showingTheCardAloneAlsoWorksWithTheColorPickerOpen() {
        val picker = ForgeLayer.Picker(CardTint.GROUND, NrHsv(120f, 1f, 0.5f))
        val card = show(CardRecipe(), background.copy(layer = picker))

        card.performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf(ForgeAction.Show(background.copy(alone = true, held = null, layer = picker))), actions)
    }

    @Test
    fun replacingTheDrawingKeepsTheSameScreenReaderToggle() {
        val passage = CardPassage("My words", 3, "Dracula", null, 9, "The letter")
        val stage = mutableStateOf(ForgeStage(pressedCard(passage.original)))
        val state = ForgeUiState(passage, object : CardTiles by unusedApi() {}, background,
            work = CardWork(CardDraft(CardRecipe())))

        compose.setContent {
            Box(Modifier.fillMaxSize().stageSemantics(state.copy(stage = stage.value)) { actions += it })
        }

        val card = compose.onNodeWithContentDescription("Your card: ${passage.original}")
        val toggle = requireNotNull(card.fetchSemanticsNode().config[SemanticsActions.OnClick].action)

        compose.runOnIdle { stage.value = ForgeStage(pressedCard(passage.original)) }

        assertSame(toggle, card.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
    }

    @Test
    fun aScreenReaderCanMarkTheWholeFirstWordWhenItsInitialIsDrawnSeparately() {
        val look = CardLook(decor = CardDecor.DROP_CAP, align = CardAlign.LEFT)
        val words = CardText(rewrite = "Dracula stood at the window looking over the moonlit road.")

        show(CardRecipe(look, words = words), ForgeView().marking())
        compose.onNodeWithContentDescription("Dracula").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf(ForgeAction.Edit(WordEdit.Mark(CardRange(0, 7), CardPen.MARKER))), actions)
    }

    @Test
    fun theCardTakesFocusBeforeTabAndSharesItsPictureActionsWithTheKeyboard() {
        val recipe = CardRecipe(CardLook(ground = CardGround.COVER), picture = CardPicture(panX = 20, zoom = 25))
        val card = show(recipe)

        card.assertIsFocused().performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.Plus)
            pressKey(Key.Enter)
        }

        assertEquals(listOf(ForgeAction.Edit(SceneEdit.Aim(12, 50, 25)), ForgeAction.Edit(SceneEdit.Aim(20, null, 38)),
            ForgeAction.Show(background.aloneOnScreen())), actions)
    }

    @Test
    fun theKeyboardCanMarkOneWord() {
        show(CardRecipe(), ForgeView().marking())

        focusWord().performKeyInput { pressKey(Key.Enter) }

        assertEquals(listOf(ForgeAction.Edit(WordEdit.Mark(CardRange(3, 8), CardPen.MARKER))), actions)
    }

    @Test
    fun theKeyboardCanSetBothEndsOfTheExcerpt() {
        show(CardRecipe(), ForgeView().paged(TextPage.PHRASE))

        focusWord().performKeyInput {
            pressKey(Key.MoveHome)
            pressKey(Key.MoveEnd)
        }

        assertEquals(listOf(ForgeAction.Edit(WordEdit.Keep(CardRange(3, 8))),
            ForgeAction.Edit(WordEdit.Keep(CardRange(0, 8)))), actions)
    }

    @Test
    fun theLastWordStaysOverTheCardInARightToLeftWindow() {
        val card = show(CardRecipe(), ForgeView().marking(), LayoutDirection.Rtl)
        val word = compose.onNodeWithContentDescription("words")

        assertTrue(word.getUnclippedBoundsInRoot().right <= card.getUnclippedBoundsInRoot().right)
    }

    private fun focusWord(): SemanticsNodeInteraction {
        compose.runOnIdle { modes.requestInputMode(InputMode.Keyboard) }

        return compose.onNodeWithContentDescription("words").requestFocus()
    }

    private fun show(recipe: CardRecipe, view: ForgeView = background,
        direction: LayoutDirection = LayoutDirection.Ltr): SemanticsNodeInteraction {
        val passage = CardPassage("My words", 3, "Dracula", null, 9, "The letter")
        val state = ForgeUiState(passage, unusedApi(), view,
            work = CardWork(CardDraft(recipe)), stage = ForgeStage(pressedCard(passage.original, recipe)))

        compose.setContent {
            modes = LocalInputModeManager.current
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.fillMaxSize().stageSemantics(state) { actions += it }) {
                    if (view.byWord) WordTargets(state, { actions += it })
                }
            }
        }

        return compose.onNodeWithContentDescription("Your card: ${state.sentence}")
    }
}
