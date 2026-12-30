package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.source.index.sha256Hex
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable

internal val CARD_KEY = Regex("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")

@Serializable
internal data class DraftCopy(
    val draft: CardDraft,
    val revision: String = UUID.randomUUID().toString(),
    val passage: String? = null,
)

@Serializable
internal data class StoredCard(
    val print: CardPrint,
    val passage: String? = null,
    val refused: Int? = null,
    val dismissed: String? = null,
) {
    val pending: Boolean get() = print.id == null && print.local != null && refused == null
}

internal class CardFiles(val root: File, val cache: File) {
    val archive = File(root, "cards.json")
    val settings = File(root, "preferences.json")
    val styles = File(root, "styles.json")
    val cards = File(root, "cards")
    val drafts = File(root, "drafts")
    val images = File(root, "images")
    val photos = File(root, "photos")

    fun card(key: String) = File(cards, "$key.json")

    fun draft(key: String) = File(drafts, "$key.json")

    fun saved(key: String): StoredCard? =
        card(key).record<StoredCard>()?.takeIf { it.print.recipe?.schema == CardRecipe.SCHEMA }

    fun pending(key: String): DraftCopy? =
        draft(key).record<DraftCopy>()?.takeIf { it.draft.recipe.schema == CardRecipe.SCHEMA }

    fun image(key: String) = File(images, "${hash(key)}.jpg")

    fun photo(key: String): File = File(photos, "${hash(key)}.jpg")

    fun original(key: String): File? = key.takeIf { CARD_KEY.matches(it) }?.let {
        File(photos, "$it.png").takeIf(File::isFile) ?: File(cache, "$it.png").takeIf(File::isFile)
    }

    companion object {

        fun of(files: File, cache: File, id: Long): CardFiles {
            val key = hash("id/$id")

            return CardFiles(File(files, "quote-cards/$key"), File(cache, "quote-card-photos/$key"))
        }

        fun hash(value: String): String = sha256Hex(value.toByteArray())
    }
}
