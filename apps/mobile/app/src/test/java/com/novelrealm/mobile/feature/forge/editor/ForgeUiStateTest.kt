package com.novelrealm.mobile.feature.forge.editor

import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.feature.forge.edit.CardLevel
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.edit.LookEdit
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
