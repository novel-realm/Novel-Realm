package com.novelrealm.mobile.core.data.card.prints.image

import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.store.files.recipeJson
import com.novelrealm.mobile.core.data.composer.decoded
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

// Nullable additions omitted by an earlier server use the editor's default.
internal val printJson = Json(recipeJson) { explicitNulls = false }

internal inline fun <reified From, reified To> From.cardFields(): To =
    printJson.decodeFromJsonElement<To>(printJson.encodeToJsonElement(this))

fun QuotePrintResponse.toCardPrint(): CardPrint {
    val design = decoded { recipe.cardFields<com.novelrealm.client.model.CardRecipe, CardRecipe>() }

    return CardPrint(id, design?.takeIf { it.schema == CardRecipe.SCHEMA }, imageUrl, width, height,
        photoUrl, createdAt = createdAt, selectedAt = selectedAt)
}
