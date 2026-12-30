package com.novelrealm.mobile.core.data.card.store.archive

import com.novelrealm.mobile.core.data.card.recipe.CardCredits
import com.novelrealm.mobile.core.data.card.recipe.CardMark
import com.novelrealm.mobile.core.data.card.recipe.CardPicture
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.card.recipe.PictureSource
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

internal const val ARCHIVE_SCHEMA = 2
private const val PERCENT = 100
private const val MAX_ZOOM = 80

@Serializable
internal data class FormerCard(
    val look: FormerLook,
    val ratio: CardRatio = CardRatio.PORTRAIT,
    val picture: FormerPicture = FormerPicture(),
    val signature: FormerSignature = FormerSignature(),
    val kept: CardRange? = null,
    val rewrite: String? = null,
    val marks: List<CardRange>? = null,
    val schema: Int = ARCHIVE_SCHEMA,
) {
    fun draft(photo: String? = picture.photo): CardDraft {
        require(schema in 1..ARCHIVE_SCHEMA)

        // In 1.15 an old excerpt still addresses the original when a rewrite replaces it in full.
        val excerpt = kept.takeIf { rewrite == null }
        val words = CardText(excerpt, rewrite, marks.orEmpty().map { CardMark(it.start, it.end) })
        val credits = CardCredits(author = signature.author, reader = signature.reader,
            chapterTitle = signature.chapterTitle)
        val recipe = CardRecipe(look.look(), ratio, picture.convert(), words, credits)

        return CardDraft(recipe, photo)
    }
}

@Serializable
internal data class FormerPicture(
    val source: PictureSource = PictureSource.COVER,
    val photo: String? = null,
    val focusX: Float? = null,
    val focusY: Float? = null,
    val zoom: Float = 1f,
) {
    fun convert() = CardPicture(
        source = source,
        panX = focusX?.let { (it * PERCENT).roundToInt().coerceIn(0, PERCENT) },
        panY = focusY?.let { (it * PERCENT).roundToInt().coerceIn(0, PERCENT) },
        zoom = ((zoom - 1f) * PERCENT).roundToInt().coerceIn(0, MAX_ZOOM),
    )
}

@Serializable
internal data class FormerSignature(
    val author: Boolean = false,
    val reader: Boolean = false,
    val chapterTitle: Boolean = false,
)
