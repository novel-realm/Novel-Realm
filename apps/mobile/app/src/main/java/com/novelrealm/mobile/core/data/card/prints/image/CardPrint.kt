package com.novelrealm.mobile.core.data.card.prints.image

import com.novelrealm.mobile.core.carddraw.type.setting.printedWords
import com.novelrealm.mobile.core.data.card.recipe.CARD_WIDTH
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.ui.date.parseInstant
import kotlinx.serialization.Serializable

/** [local] identifies one immutable picture on its author's phone. [id] is set once the server holds it. */
@Serializable
data class CardPrint(
    val id: Long? = null,
    val recipe: CardRecipe? = null,
    val imageUrl: String? = null,
    val width: Int = WIDTH,
    val height: Int = (recipe?.ratio ?: CardRatio.PORTRAIT).height,
    val photo: String? = null,
    val local: String? = null,
    val createdAt: String? = null,
    val selectedAt: String? = null,
) {
    val draft: CardDraft? get() = recipe?.let { CardDraft(it, photo) }
    internal val updatedAt: String? get() = selectedAt ?: createdAt

    companion object {
        const val WIDTH = CARD_WIDTH
    }
}

/** A plain quote keeps its passage. A print with an unreadable recipe must never expose a possible cut. */
internal fun CardPrint?.excerpt(original: String?, language: String?): String? =
    if (this == null || original == null) original else recipe?.printedWords(original, language)

/** A list can still hold an old server snapshot when a local edit has just been saved. */
fun CardPrint?.live(remote: CardPrint?): CardPrint? = when {
    this == null -> remote
    remote == null || remote.id == id || local != null && id == null -> this
    updatedAt != null && compareValues(parseInstant(updatedAt), parseInstant(remote.updatedAt)) >= 0 -> this
    else -> remote
}
