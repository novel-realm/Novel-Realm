package com.novelrealm.mobile.core.data.card.dressing

import com.novelrealm.mobile.core.data.card.recipe.CardAlign
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.card.recipe.CardDecor
import com.novelrealm.mobile.core.data.card.recipe.CardFrame
import com.novelrealm.mobile.core.data.card.recipe.CardLook
import com.novelrealm.mobile.core.data.card.recipe.CardMatter
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardStyle
import com.novelrealm.mobile.core.data.card.recipe.CardVoice
import java.lang.Character.UnicodeScript
import kotlin.random.Random

private const val SHORT_LENGTH = 45
private const val LONG_LENGTH = 100
private const val POSTER_LENGTH = 70
private const val SMALL_WORDS_LENGTH = 110
private const val LOUD_LENGTH = 50
private val WIDE_SCRIPTS =
    setOf(UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.HANGUL)

private val QUIET_VOICES = listOf(CardVoice.ROMAN, CardVoice.TENDER, CardVoice.ELEGANT, CardVoice.MODERN)
private val LOUD_VOICES = QUIET_VOICES + listOf(CardVoice.EPIC, CardVoice.POSTER, CardVoice.HANDWRITTEN)
private val MIXED_TINTS = listOf(CardColor.AUTO, CardColor.KEY, CardColor.MID, CardColor.DEEP, CardColor.PALE,
    CardColor.PAPER, CardColor.SECOND)

/** What a message of the « System » looks like: brackets, levels, statistics, awakenings, names in capitals. */
private val SYSTEM_SIGNS = listOf(
    Regex("""[\[【<][^\]】>]*\p{L}[^\]】>]*[\]】>]"""),
    Regex(
        """\b(level|lvl|niveau|rank|rang|quest|quête|skill|compétence|class|classe|hp|mp|xp|exp)""" +
            """[\s\u00A0\u202F]*(:|up\b|\d)""",
        RegexOption.IGNORE_CASE,
    ),
    Regex("""\b(votre|ton|ta)\s+(talent|compétence|pouvoir|don)\s+s['’]éveille\b""", RegexOption.IGNORE_CASE),
    Regex("""\byour\s+(talent|skill|ability|power)\s+(has\s+)?awaken(s|ed)\b""", RegexOption.IGNORE_CASE),
    Regex("""\p{Lu}{3,}([ '’-]+\p{Lu}{2,})+"""),
)

/** What a sentence asks of a style, with the styles that suit it, the best first. */
internal enum class SentenceShape(val styles: List<CardStyle>) {
    SHORT(
        listOf(CardStyle.POSTER, CardStyle.MONOCHROME, CardStyle.SILENCE, CardStyle.STRIPS, CardStyle.SYSTEM,
            CardStyle.GREAT_SKY, CardStyle.HALF),
    ),
    MEDIUM(
        listOf(CardStyle.GREAT_SKY, CardStyle.ETCHING, CardStyle.ANNOTATED, CardStyle.HALF, CardStyle.PAGE,
            CardStyle.BOOK, CardStyle.SYSTEM),
    ),
    LONG(
        listOf(CardStyle.PAGE, CardStyle.ANNOTATED, CardStyle.ETCHING, CardStyle.HALF, CardStyle.GREAT_SKY,
            CardStyle.BOOK, CardStyle.SYSTEM),
    ),
    SYSTEM(
        listOf(CardStyle.SYSTEM, CardStyle.POSTER, CardStyle.STRIPS, CardStyle.SILENCE, CardStyle.GREAT_SKY,
            CardStyle.HALF, CardStyle.PAGE),
    );

    companion object {
        fun of(sentence: String): SentenceShape = when {
            SYSTEM_SIGNS.any { it.containsMatchIn(sentence) } -> SYSTEM
            sentence.breadth < SHORT_LENGTH -> SHORT
            sentence.breadth <= LONG_LENGTH -> MEDIUM
            else -> LONG
        }
    }
}

/** The card in a style and a voice drawn by lot, its sentence and its picture kept. */
internal fun CardRecipe.mixed(sentence: String, limits: CardLimits, random: Random): CardRecipe {
    val style = limits.styles.filter { it.id != look.style && it.holds(sentence.breadth) }.random(random).look
    val voices = (if (sentence.breadth < LOUD_LENGTH) LOUD_VOICES else QUIET_VOICES).filter { it in limits.voices }
    val voice = (voices + limits.dress(style).voice).distinct().random(random)
    val mixed = style.voiced(voice).copy(align = listOf(style.alignFor(voice), CardAlign.LEFT).weighted(random))

    return wear(if (style.ground.pictured) mixed.weathered(random) else mixed.papered(random))
}

private fun CardStyle.holds(length: Int): Boolean = when (this) {
    CardStyle.POSTER, CardStyle.MONOCHROME -> length <= POSTER_LENGTH
    CardStyle.SILENCE, CardStyle.SYSTEM, CardStyle.STRIPS -> length <= SMALL_WORDS_LENGTH
    else -> true
}

private fun CardLook.papered(random: Random): CardLook = copy(
    tint = MIXED_TINTS.random(random),
    matter = listOf(CardMatter.SMOOTH, CardMatter.SMOOTH, CardMatter.PAPER, CardMatter.CLOTH).random(random),
    frame = if (decor == CardDecor.NONE) (CardFrame.entries + CardFrame.NONE).random(random) else CardFrame.NONE,
)

private fun CardLook.weathered(random: Random): CardLook =
    copy(matter = listOf(CardMatter.SMOOTH, CardMatter.RAIN, CardMatter.SNOW).weighted(random))

/** One of these, the first as likely as the others together. */
private fun <T> List<T>.weighted(random: Random): T = if (random.nextBoolean()) first() else drop(1).random(random)

/** The room a sentence takes, a wide letter counting for two. */
private val String.breadth: Int
    get() = length + codePoints().filter { UnicodeScript.of(it) in WIDE_SCRIPTS }.count().toInt()
