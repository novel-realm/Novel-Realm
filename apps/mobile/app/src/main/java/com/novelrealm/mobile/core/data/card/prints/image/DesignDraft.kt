package com.novelrealm.mobile.core.data.card.prints.image

import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.mobile.core.data.card.store.archive.FormerCard
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.card.store.files.recipeJson
import com.novelrealm.mobile.core.data.composer.decoded
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

fun QuoteCardResponse.toCardDraft(): CardDraft? = decoded {
    val fields = recipeJson.encodeToJsonElement(design)

    recipeJson.decodeFromJsonElement<FormerCard>(fields).draft(photoUrl)
}
