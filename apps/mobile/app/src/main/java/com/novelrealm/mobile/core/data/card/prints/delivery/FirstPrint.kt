package com.novelrealm.mobile.core.data.card.prints.delivery

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.prints.image.toCardDraft
import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_NOT_FOUND

/** The first JPEG also completes earlier posts and messages. Only the author's original design may fill them in. */
internal class FirstPrint(
    private val quotes: QuoteApi,
    private val draw: suspend (CardPassage, CardDraft) -> ApiResult<CardPrint>,
    private val upload: PrintUpload,
) : PrintUpload {
    override suspend fun send(quoteId: Long, print: CardPrint, current: Boolean): ApiResult<CardPrint> {
        val read = safeApiCall {
            val chapter = quotes.anchor(quoteId).chapterId

            quotes.listInChapter(chapter).find { it.quote.id == quoteId }?.quote
        }

        val quote = read.dataOrNull()

        return when {
            read is ApiResult.Error -> read
            quote == null -> ApiResult.Error(HTTP_NOT_FOUND, "", reason = "QUOTE_NOT_FOUND")
            quote.print != null || quote.card == null -> upload.send(quoteId, print, current)
            else -> complete(quote, print, current)
        }
    }

    private suspend fun complete(quote: QuoteResponse, print: CardPrint, current: Boolean): ApiResult<CardPrint> {
        val draft = quote.card?.toCardDraft()
            ?: return ApiResult.Error(HTTP_BAD_REQUEST, "", reason = "QUOTE_CARD_INVALID_CARD")

        // The background conversion is already sending the original. A foreground edit or a send may have won the race.
        val first = if (draft == print.draft) null else original(quote, draft)

        return if (first is ApiResult.Error) first else upload.send(quote.id, print, current)
    }

    private suspend fun original(quote: QuoteResponse, draft: CardDraft) =
        when (val ready = draw(CardPassage.from(quote), draft)) {
            is ApiResult.Error -> ready
            is ApiResult.Success -> upload.send(quote.id, ready.data, current = false)
        }
}
