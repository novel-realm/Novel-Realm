package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.client.model.QuoteResponse

/**
 * A [QuoteApi] that answers each call through its `on...` handler, which a test replaces to answer, record, fail or
 * wait. A call no test set up answers empty, or fails when it has no empty answer. [onList] receives the filter the
 * query parameters stand for, and the page.
 */
class FakeQuoteApi : QuoteApi {

    /** The key of each creation received, in order. */
    val keys = mutableListOf<String?>()
    var onCreate: suspend (Long, CreateQuoteRequest) -> QuoteResponse =
        { _, _ -> throw UnsupportedOperationException() }
    var onList: suspend (QuoteFilter, Int) -> PageResponseQuoteResponse = { _, _ -> quotePage() }
    var onListInChapter: suspend (Long) -> List<ChapterQuoteResponse> = { emptyList() }
    var onCounts: suspend () -> List<NovelQuoteCountResponse> = { emptyList() }
    var onAnchor: suspend (Long) -> QuoteAnchorResponse = { throw UnsupportedOperationException() }
    var onDelete: suspend (Long) -> Unit = {}
    var onMarkSpoiler: suspend (Long, Boolean) -> Unit = { _, _ -> }

    override suspend fun create(
        chapterId: Long,
        createQuoteRequest: CreateQuoteRequest,
        idempotencyKey: String?,
    ): QuoteResponse {
        keys += idempotencyKey

        return onCreate(chapterId, createQuoteRequest)
    }

    override suspend fun list(
        novelId: Long?,
        q: String?,
        sort: String?,
        days: Int?,
        page: Int?,
        size: Int?,
        novelIds: List<Long>?,
    ): PageResponseQuoteResponse =
        onList(
            QuoteFilter(
                novelId = novelId,
                novelIds = novelIds.orEmpty().toSet(),
                query = q,
                sort = sort ?: QuoteFilter.SORT_RECENT,
                days = days ?: QuoteFilter.ALL_TIME,
            ),
            page ?: 0,
        )

    override suspend fun listInChapter(chapterId: Long): List<ChapterQuoteResponse> = onListInChapter(chapterId)

    override suspend fun counts(): List<NovelQuoteCountResponse> = onCounts()

    override suspend fun anchor(quoteId: Long): QuoteAnchorResponse = onAnchor(quoteId)

    override suspend fun delete(quoteId: Long) = onDelete(quoteId)

    override suspend fun markSpoiler(quoteId: Long) = onMarkSpoiler(quoteId, true)

    override suspend fun unmarkSpoiler(quoteId: Long) = onMarkSpoiler(quoteId, false)
}
