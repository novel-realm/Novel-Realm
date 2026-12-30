package com.novelrealm.mobile.core.data.card.store.archive

import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.files.CardFiles
import com.novelrealm.mobile.core.data.card.store.files.preferences
import com.novelrealm.mobile.core.data.card.store.files.styles
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CardMigrationTest {
    @get:Rule val temp = TemporaryFolder()

    private val files by lazy { CardFiles(temp.newFolder(), temp.newFolder()) }
    private val migration by lazy { CardMigration(files) { "Style $it" } }

    @Test
    fun recoversEveryTemplateAndTheSerifVoiceOfGlow() {
        val pairs = mapOf("VOILE" to CardStyle.GREAT_SKY, "CONTREJOUR" to CardStyle.GREAT_SKY,
            "FENETRE" to CardStyle.HALF, "LUEUR" to CardStyle.SILENCE, "PAGE" to CardStyle.PAGE)

        pairs.forEach { (old, style) -> assertEquals(style.id, FormerLook(old).look().style) }
        assertEquals(CardVoice.ROMAN, FormerLook("LUEUR").look().voice)
    }

    @Test
    fun keepsEveryChoiceAndPromotesTheCachedPhotoBeforeRetiringTheArchive() {
        files.archive.writeText(ARCHIVE)
        File(files.cache, "$PHOTO.png").writeText("picture")

        migration.run()

        assertSavedCard()
        assertEquals(CardRange(2, 12), files.pending("12")?.draft?.recipe?.words?.kept)
        assertEquals(CardStyle.PAGE.look, files.pending("12")?.draft?.recipe?.look)
        assertTrue(files.preferences().marked)
        assertEquals(CardStyle.HALF.look, files.preferences().last)
        assertEquals(CardRatio.PORTRAIT, files.preferences().preferences(files.styles()).start.ratio)
        assertFalse(files.archive.exists())
    }

    private fun assertSavedCard() {
        val saved = requireNotNull(files.saved("12")?.print)
        val recipe = requireNotNull(saved.recipe)

        assertEquals(PHOTO, saved.photo)
        assertEquals("picture", File(files.photos, "$PHOTO.png").readText())
        assertEquals(PictureSource.PHOTO, recipe.picture.source)
        assertEquals(25, recipe.picture.panX)
        assertEquals(75, recipe.picture.panY)
        assertEquals(40, recipe.picture.zoom)

        assertEquals(CardCredits(author = true, reader = true, chapterTitle = true), recipe.credits)
        assertNull(recipe.words.kept)
        assertEquals("Turn back", recipe.words.rewrite)
        assertEquals(listOf(CardMark(0, 4)), recipe.words.marks)
        assertEquals(CardRatio.STORY, recipe.ratio)
        assertEquals(CardColor.KEY, recipe.look.tint)
        assertEquals(CardVoice.MODERN, recipe.look.voice)
    }

    @Test
    fun retriesAfterInterruptionWithoutReplacingNewWorkOrCreatingStylesTwice() {
        interruptBeforeWritingDrafts()
        files.card("12").writeText("a later version")
        migration.run()

        val styles = files.styles()

        files.archive.writeText(ARCHIVE)
        migration.run()

        assertEquals("a later version", files.card("12").readText())
        assertEquals(listOf("Style 2", "Style 1"), styles.styles.map { it.name })

        val (page, sky) = styles.styles
        assertEquals(CardStyle.PAGE.look.copy(style = page.id), page.look)
        assertEquals(CardStyle.GREAT_SKY.look.copy(style = sky.id), sky.look)
        assertEquals(styles, files.styles())
        assertEquals(2, styles.changes.size)
        assertFalse(files.archive.exists())
    }

    private fun interruptBeforeWritingDrafts() {
        files.archive.writeText(ARCHIVE)
        files.drafts.writeText("cannot create a draft folder")

        assertThrows(IOException::class.java) { migration.run() }
        assertEquals(ARCHIVE, files.archive.readText())
        assertTrue(files.card("12").isFile)

        files.drafts.delete()
    }

    @Test
    fun aBrokenStyleDoesNotPreventRestoringTheRestOfTheArchive() {
        files.archive.writeText(ARCHIVE.replace("FENETRE", "FUTURE")
            .replace(""""template":"VOILE"}]""", """"template":"FUTURE"}]"""))

        migration.run()

        assertTrue(files.archive.isFile)
        assertNull(files.preferences().last)
        assertEquals(CardRatio.PORTRAIT, files.preferences().preferences(files.styles()).start.ratio)
        assertEquals("Style 2", files.styles().styles.single().name)
        assertEquals(PHOTO, files.saved("12")?.print?.photo)
    }

    @Test
    fun aFutureEntryLeavesItsArchiveAndTheOtherCardsReadable() {
        files.archive.writeText(ARCHIVE.replace(""""ratio":"STORY"""", """"schema":10"""))

        migration.run()

        assertTrue(files.archive.isFile)
        assertFalse(files.card("12").exists())
        assertEquals(CardStyle.PAGE.look, files.pending("12")?.draft?.recipe?.look)

        files.draft("12").delete()
        migration.run()

        assertFalse(files.draft("12").exists())
    }

    private companion object {
        const val PHOTO = "6b55a4e2-7d9d-4df4-b8e9-fb38aeea1c22"
        const val ARCHIVE = """{
            "lastLook":{"template":"FENETRE"},"lastRatio":"SQUARE",
            "looks":[{"template":"PAGE"},{"template":"VOILE"}],
            "cards":{"quote/12":{"look":{"template":"VOILE","tint":"PALETTE_1","family":"SANS"},
              "ratio":"STORY","picture":{"source":"PHOTO","photo":"$PHOTO","focusX":0.25,"focusY":0.75,"zoom":1.4},
              "signature":{"author":true,"reader":true,"chapterTitle":true},"kept":{"start":2,"end":12},
              "rewrite":"Turn back","marks":[{"start":0,"end":4}]}},
            "drafts":{"quote/12":{"look":{"template":"PAGE"},"kept":{"start":2,"end":12}}}
        }"""
    }
}
