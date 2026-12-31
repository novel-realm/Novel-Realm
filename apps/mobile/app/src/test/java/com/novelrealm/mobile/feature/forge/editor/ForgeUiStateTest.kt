package com.novelrealm.mobile.feature.forge.editor

import com.novelrealm.mobile.core.data.card.dressing.CardLimits
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardGround
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.LookEdit
import com.novelrealm.mobile.feature.forge.edit.SceneEdit
import com.novelrealm.mobile.feature.forge.tile.CardTiles
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgeUiStateTest {
    private val card = CardDraft(CardRecipe(CardStyle.GREAT_SKY.look))
    private val photo = SceneEdit.Picture(CardPicture(PictureSource.PHOTO), "sea.webp")

    @Test
    fun choosingThePictureAndTheStyleInEitherOrderMakesTheSameCard() {
        val painting = SceneEdit.Picture(CardPicture(PictureSource.PAINTING, "vesuvius"))
        val words = CardText(rewrite = "The sea was calm. ".repeat(24), marks = listOf(CardMark(4, 7)))

        for (ground in CardGround.entries.filter { it.pictured }) {
            val look = CardStyle.GREAT_SKY.look.copy(ground = ground)

            for (ratio in CardRatio.entries) {
                val start = state(CardDraft(CardRecipe(look, ratio, words = words)))

                if (ground != CardGround.BOOK) checkOrders(start, listOf(photo, painting))

                val covered = start.copy(limits = CardLimits())
                checkOrders(covered, listOf(photo, painting, SceneEdit.Picture(CardPicture())))
            }
        }
    }

    private fun checkOrders(start: ForgeUiState, pictures: List<SceneEdit.Picture>) {
        for (style in start.limits.styles) {
            val dress = SceneEdit.Dress(style.look)

            for (pick in pictures) {
                val expected = start.applyEdit(dress).applyEdit(pick)
                val actual = start.applyEdit(pick).applyEdit(dress)

                val ground = if (style.look.ground.pictured) style.look.ground else start.work?.ground

                assertEquals(ground, expected.recipe?.look?.ground)
                assertEquals("$style after $pick on $ground", expected.draft, actual.draft)
            }
        }
    }

    @Test
    fun removingThePictureLeavesPaperBareUntilAPicturedStyleBringsItBack() {
        val pictured = state(card).applyEdit(photo)
        val hidden = pictured.applyEdit(SceneEdit.Ground(CardGround.PLAIN))
        val page = hidden.applyEdit(SceneEdit.Dress(CardStyle.PAGE.look))
        val back = page.applyEdit(SceneEdit.Dress(CardStyle.HALF.look))

        assertEquals(CardStyle.PAGE.look, page.recipe?.look)
        assertEquals(photo.picture, back.recipe?.picture)
        assertEquals(CardGround.HALF, back.recipe?.look?.ground)
        assertEquals(hidden.draft, page.work?.undone()?.draft)
        assertEquals(pictured.draft, hidden.work?.undone()?.draft)
    }

    @Test
    fun onlyACoverChosenByHandFollowsTheCardOntoPaper() {
        val start = state(card).copy(limits = CardLimits())
        val page = start.applyEdit(SceneEdit.Dress(CardStyle.PAGE.look))
        val cover = page.applyEdit(SceneEdit.Picture(CardPicture()))
        val next = SceneEdit.Dress(CardStyle.ANNOTATED.look)

        assertEquals(CardGround.PLAIN, page.applyEdit(next).recipe?.look?.ground)
        assertEquals(CardGround.COVER, cover.applyEdit(next).recipe?.look?.ground)
        assertEquals(cover.draft, cover.applyEdit(next).work?.undone()?.draft)
    }

    @Test
    fun aKeptStyleStillMatchesWithAFramedPhotoButNotAfterAChangeOfType() {
        val page = SavedStyle("one", "Paper", CardStyle.PAGE.look.copy(style = "one"))
        val start = state(card).copy(shelf = ForgeShelf(listOf(page)))
        val framed = start.applyEdit(photo).applyEdit(SceneEdit.Aim(15, 47, 32))
        val worn = framed.applyEdit(SceneEdit.Dress(page.look))
        val work = requireNotNull(worn.work)
        val bold = work.draft.recipe.look.copy(bold = true)

        assertEquals(page, worn.matchingStyle)
        assertEquals(framed.recipe?.picture, worn.recipe?.picture)
        assertEquals(framed.draft, work.undone().draft)
        assertNull(worn.applyEdit(SceneEdit.Dress(bold)).matchingStyle)
    }

    private fun ForgeUiState.applyEdit(edit: SceneEdit): ForgeUiState {
        val current = requireNotNull(work)

        return copy(work = current.edited(current.draft.edited(edit)))
    }

    @Test
    fun reopeningADifferentDraftPutsTheSavedCardOneUndoAway() {
        val draft = CardDraft(CardRecipe(CardStyle.PAGE.look), "sea.webp", CardGround.HALF)
        val opened = state(null).opened(draft, card, ForgeShelf())
        val afterEdit = opened.applyEdit(photo)
        val restored = requireNotNull(afterEdit.work).undone()
        val saved = restored.undone()

        assertEquals(draft, restored.draft)
        assertEquals(card, saved.draft)
        assertFalse(saved.canUndo)
        assertFalse(opened.copy(work = saved).fresh)
        assertEquals(draft, saved.redone().draft)
        assertEquals(CardGround.HALF, saved.redone().ground)
    }

    @Test
    fun aNewCardOrAnUnchangedPrintHasNoExtraUndoStep() {
        val draft = card.copy(photo = "unused.webp", lastPicture = CardGround.HALF)

        for (saved in listOf(null, card)) {
            val work = requireNotNull(state(null).opened(draft, saved, ForgeShelf()).work)

            assertEquals(draft, work.draft)
            assertFalse(work.canUndo)
        }
    }

    @Test
    fun aHiddenEffectOnlyBelongsToTheDraft() {
        val half = state(card).applyEdit(SceneEdit.Ground(CardGround.HALF))
        val bare = half.applyEdit(SceneEdit.Ground(CardGround.PLAIN))
        val stored = requireNotNull(bare.work).draft
        val print = stored.sent()
        val reopened = state(stored).copy(kept = print)

        assertEquals(CardGround.COVER, print.lastPicture)
        assertFalse(reopened.fresh)
        assertEquals(CardGround.HALF, reopened.applyEdit(photo).recipe?.look?.ground)
    }

    @Test
    fun aCardIsToSaveUntilItIsTheOneSaved() {
        assertFalse(state(null).fresh)
        assertTrue(state(card).fresh)
        assertFalse(state(card).copy(kept = card).fresh)
        assertTrue(state(card).copy(kept = CardDraft(CardRecipe())).fresh)
    }

    @Test
    fun aPhotoThatIsNoLongerOnTheCardNeitherLeavesNorCountsAsAChange() {
        val spare = card.copy(photo = "sea.webp")
        val worn = spare.copy(recipe = card.recipe.copy(picture = CardPicture(PictureSource.PHOTO)))

        assertNull(spare.sent().photo)
        assertEquals("sea.webp", worn.sent().photo)
        assertFalse(state(spare).copy(kept = card).fresh)
    }

    @Test
    fun theEditUnderAFingerIsSeenAndNotYetMade() {
        val state = state(card).copy(preview = LookEdit.Level(CardLevel.BLUR, 30f))

        assertEquals(30, state.recipe?.look?.blur)
        assertEquals(0, state.work?.draft?.recipe?.look?.blur)
    }

    @Test
    fun aRestoredExcerptBeyondTheRewriteShowsTheWholeRewriteLikeThePress() {
        val words = CardText(kept = CardRange(12, 16), rewrite = "It is dark")

        assertEquals("It is dark", state(CardDraft(CardRecipe(words = words))).sentence)
    }

    @Test
    fun theSentenceIsTheOneTheCardShows() {
        val cut = card.copy(recipe = CardRecipe(CardLook(), words = CardText(kept = CardRange(0, 8))))

        assertEquals("Le monde", state(cut).sentence)
        assertEquals("Le monde se tait.", state(null).sentence)
    }

    @Test
    fun aSliderUpdatesTheCardAndItsValueWithoutRefreshingAllTheTools() = runTest {
        val start = state(card)
        val slide = start.copy(preview = LookEdit.Level(CardLevel.BLUR, 30f))
        val further = slide.copy(preview = LookEdit.Level(CardLevel.BLUR, 60f))
        val saved = state(further.draft)

        val controls = flowOf(start, slide, further, saved).controls().toList()

        assertEquals(listOf(0, 60), controls.map { it.recipe?.look?.blur })
        assertEquals(30, slide.recipe?.look?.blur)
    }

    private fun state(draft: CardDraft?) =
        ForgeUiState(CardPassage("Le monde se tait.", 3, "Dracula", null, 9, "The letter"),
            object : CardTiles by unusedApi() {}, work = draft?.let(::CardWork))
}
