package com.novelrealm.mobile.feature.forge.tile

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.forge.edit.CardWork
import com.novelrealm.mobile.feature.forge.editor.ForgeShelf
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.keep.startNotice
import com.novelrealm.mobile.testing.unusedApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StyleTileTest {
    private val sky = CardStyle.GREAT_SKY.look
    private val bold = sky.copy(bold = true)

    @Test
    fun theStartingNoticeNamesTheSameStyleAsTheNextCard() {
        val shelf = ForgeShelf(listOf(own("Sea", bold)))
        val message = R.string.forge_style_first_on_message
        val etching = UiText.Resource(R.string.forge_style_etching_label)

        assertEquals(UiText.Resource(message, listOf(etching)), shelf.startNotice(CardStyle.ETCHING.id))
        assertEquals(UiText.Resource(message, listOf(UiText.Raw("Sea"))), shelf.startNotice("Sea"))
        assertEquals(UiText.Resource(R.string.forge_style_first_off_message), shelf.startNotice(sky.style))
        assertNull(shelf.startNotice("deleted"))
    }

    @Test
    fun aStyleKeptFromTheCardTakesTheRingAndLeavesTheCardAlone() {
        val before = state(bold)
        val after = before.copy(shelf = ForgeShelf(listOf(own("one", bold))), justKept = "one")

        assertEquals(listOf(sky.style), ringed(before))
        assertEquals(listOf("one"), ringed(after))
        assertFalse(after.copy(kept = after.work?.draft).fresh)
    }

    @Test
    fun ofTwoStylesAlikeTheOneChosenWearsTheRing() {
        val twins = listOf(own("one", sky), own("two", sky))

        assertEquals(listOf("two"), ringed(state(sky.copy(style = "two"), twins)))
        assertEquals(listOf(sky.style), ringed(state(sky, twins)))
        assertEquals("one", state(sky, twins).matchingStyle?.id)
    }

    @Test
    fun aStyleChangedSinceStillWearsItsRing() =
        assertEquals(listOf("one"), ringed(state(bold.copy(style = "one"), listOf(own("one", sky)))))

    private fun ringed(state: ForgeUiState): List<String> =
        (CardStyle.entries.map(ForgeStyle::of) + state.keptStyles).filter(state::wears).map { it.key }

    private fun own(id: String, look: CardLook) = SavedStyle(id, id, look.copy(style = id))

    private fun state(look: CardLook, styles: List<SavedStyle> = emptyList()) =
        ForgeUiState(CardPassage("Le monde se tait.", 3, "Dracula", null, 9, "The letter"), unusedApi(),
            work = CardWork(CardDraft(CardRecipe(look))), shelf = ForgeShelf(styles))
}
