package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MEDIUM_SENTENCE = "La forêt s’est tue d’un seul coup. Même le vent attendait."
private const val LONG_SENTENCE = "Il avait appris à sourire avec un autre visage, à marcher avec un autre pas, et " +
    "chaque soir, devant le miroir, il répétait son propre nom."

class StyleChoiceTest {
    @Test
    fun theLengthOfASentenceSaysWhatSuitsIt() {
        assertEquals(SentenceShape.SHORT, SentenceShape.of("La nuit sourit la première."))
        assertEquals(SentenceShape.MEDIUM, SentenceShape.of(MEDIUM_SENTENCE))
        assertEquals(SentenceShape.LONG, SentenceShape.of(LONG_SENTENCE))
        assertEquals(SentenceShape.MEDIUM, SentenceShape.of("他戴上帽子，向浓雾致意，然后穿过街道，仿佛没有人能看见他。"))
    }

    @Test
    fun anAwakeningNoticeLeadsWithSystemEvenWithoutBrackets() {
        val message = "Votre talent s’éveille. Il vous reste dix secondes pour choisir."

        assertEquals(CardStyle.SYSTEM, SentenceShape.of(message).styles.first())
        assertEquals(SentenceShape.SYSTEM, SentenceShape.of("Ta compétence s'éveille !"))
        assertEquals(SentenceShape.SYSTEM, SentenceShape.of("Your skill has awakened."))
        assertNotEquals(SentenceShape.SYSTEM, SentenceShape.of("Votre talent pour le dessin s’éveille enfin."))
        assertNotEquals(SentenceShape.SYSTEM, SentenceShape.of("Le village s’éveille."))
    }

    @Test
    fun aMessageOfTheSystemIsKnownByItsShape() {
        listOf(
            "[You have slain a Dormant Beast.]", "【Ding! A new skill awakens】", "Level: 12", "Niveau 4 atteint.",
            "NIGHTMARE SPELL bids you welcome.", "She had won a level up.",
        ).forEach { assertEquals(it, SentenceShape.SYSTEM, SentenceShape.of(it)) }

        listOf("He took it all in, level-headed.", "[…] et la brume revint.", "The NPC smiled.")
            .forEach { assertNotEquals(it, SentenceShape.SYSTEM, SentenceShape.of(it)) }
    }

    @Test
    fun aDrawKeepsTheSentenceAndThePicture() {
        val card = CardRecipe(CardStyle.HALF.look, picture = CardPicture(PictureSource.PHOTO, panY = 32, zoom = 12),
            words = CardText(marks = listOf(CardMark(0, 2))))

        repeat(40) { seed ->
            val mixed = card.mixed("La nuit sourit.", CardLimits(), Random(seed))

            assertNotEquals(card.look.style, mixed.look.style)
            assertTrue(mixed.look.ground.pictured)
            assertEquals(card.words to card.picture, mixed.words to mixed.picture)
        }
    }

    @Test
    fun aDrawGivesALongSentenceOnlyWhatCanHoldIt() {
        val limits = CardLimits(covered = false, voices = listOf(CardVoice.ROMAN, CardVoice.EPIC))
        val drawn = (0..60).map { CardRecipe().mixed(LONG_SENTENCE, limits, Random(it)).look }
        val small = listOf(CardStyle.POSTER, CardStyle.MONOCHROME, CardStyle.SILENCE, CardStyle.STRIPS, CardStyle.BOOK)

        assertTrue(drawn.all { it.voice == CardVoice.ROMAN })
        assertFalse(drawn.any { look -> small.any { it.id == look.style } })
    }
}
