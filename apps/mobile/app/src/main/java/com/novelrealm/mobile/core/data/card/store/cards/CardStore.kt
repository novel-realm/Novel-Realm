package com.novelrealm.mobile.core.data.card.store.cards

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardColor
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.flow.Flow

/** The signed-in member's live cards. A post or message always carries its own frozen print. */
interface CardStore {
    val preferences: Flow<CardPreferences>

    fun card(quoteId: Long): Flow<CardPrint?>

    fun draft(quoteId: Long): Flow<CardDraft?>

    suspend fun open(quoteId: Long?, passage: CardPassage, remote: CardPrint?): CardDraft

    suspend fun save(quoteId: Long?, passage: CardPassage, draft: CardDraft): ApiResult<CardPrint>

    suspend fun writeDraft(quoteId: Long?, passage: CardPassage, draft: CardDraft): Boolean

    suspend fun dropDraft(quoteId: Long?, passage: CardPassage): Boolean

    suspend fun picked(color: CardColor)

    suspend fun marked()
}
