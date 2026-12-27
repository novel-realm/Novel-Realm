package com.novelrealm.mobile.app.reaction

import com.novelrealm.mobile.core.data.emoji.EmojiCatalog
import com.novelrealm.mobile.core.data.emoji.EmojiSearchResult
import com.novelrealm.mobile.core.data.emoji.ReactionPaletteSnapshot
import com.novelrealm.mobile.core.ui.emoji.palette.EmojiCategory
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPaletteEvents
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionPaletteUiStateTest {
    private val entry = listOf("👍", "people", "👍🏻 👍🏿", "pouce", "thumb").joinToString("\t")
    private val catalog = EmojiCatalog.parse(sequenceOf(entry)) { it != "👍🏿" }

    private fun state(tone: String) = ReactionPaletteUiState(
        ReactionPaletteSnapshot(catalog.groups, catalog.entries, mapOf("👍" to tone)),
        EmojiSearchResult("thumb", catalog.entries),
    )

    @Test
    fun aSavedToneUnavailableInTheCurrentFontFallsBackToTheBaseEverywhere() {
        val palette = state("👍🏿").toPalette(ReactionPaletteEvents(), Locale.US)

        assertEquals("👍", palette.frequent.single().emoji)
        assertEquals("👍", palette.results.choices.single().emoji)
        assertEquals("👍", palette.page(EmojiCategory.People).single().emoji)
    }

    @Test
    fun theChosenToneAndLocalizedNameFollowTheEmojiIntoTheBarAndSearch() {
        val palette = state("👍🏻").toPalette(ReactionPaletteEvents(), Locale.FRENCH)
        val choice = palette.frequent.single()

        assertEquals("👍🏻", choice.emoji)
        assertEquals("pouce", palette.nameOf(choice.emoji))
        assertEquals(choice, palette.results.choices.single())
        assertEquals(choice, palette.page(EmojiCategory.People).single())
    }
}
