package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.api.QuoteCardApi
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.client.model.QuoteCardDesign
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.anchor.alsoLogMismatch
import com.novelrealm.mobile.core.data.anchor.logAnchorMismatch
import com.novelrealm.mobile.core.data.carddesign.CardDesignServer
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** The quotes of a page: the list of the server is numbered, page after page. */
internal const val QUOTES_PER_PAGE = 20

private const val JPEG = "image/jpeg"
private const val CHANGES_BUFFER = 16

/**
 * The quotes of the member and their cards. A quote carries the anchor of its passage, which the server refuses when
 * its own text hashes otherwise: [mismatchLog] receives that refusal.
 */
class QuoteRepository(
    private val quoteApi: QuoteApi,
    private val cardApi: QuoteCardApi,
    private val mismatchLog: (String) -> Unit = ::logAnchorMismatch,
) : CardDesignServer {
    private val changes = MutableSharedFlow<Long>(extraBufferCapacity = CHANGES_BUFFER)

    /**
     * The quotes kept from a chapter, and those whose card the server took, as each happens: the profile, open behind
     * La Forge, shows them without being read again by hand.
     */
    val changed: SharedFlow<Long> = changes.asSharedFlow()

    suspend fun create(chapterId: Long, request: CreateQuoteRequest): ApiResult<QuoteResponse> {
        val result = safeApiCall { quoteApi.create(chapterId, request) }
            .alsoLogMismatch(chapterId, request.blockIndex, mismatchLog)

        if (result is ApiResult.Success) changes.tryEmit(result.data.id)

        return result
    }

    /**
     * The collection, filtered and sorted by the server: the list is paged, so a filter or a sort applied by the app
     * would only reach the pages already loaded.
     */
    suspend fun list(filter: QuoteFilter, page: Int): ApiResult<PageResponseQuoteResponse> = safeApiCall {
        quoteApi.list(
            novelId = filter.novelId,
            q = filter.query?.takeIf { it.isNotBlank() },
            sort = filter.sort,
            days = filter.days,
            page = page,
            size = QUOTES_PER_PAGE,
            novelIds = filter.novelIds.toList().ifEmpty { null },
        )
    }

    suspend fun counts(): ApiResult<List<NovelQuoteCountResponse>> = safeApiCall { quoteApi.counts() }

    /** The quote placed by the server on its text, with its anchor as stored for the app to place it on its own. */
    suspend fun anchor(quoteId: Long): ApiResult<QuoteAnchorResponse> = safeApiCall { quoteApi.anchor(quoteId) }

    suspend fun delete(quoteId: Long): ApiResult<Unit> = safeApiCall { quoteApi.delete(quoteId) }

    /** Marks the quote as a spoiler, or takes the mark back; its publication follows. */
    suspend fun markSpoiler(quoteId: Long, spoiler: Boolean): ApiResult<Unit> = safeApiCall {
        if (spoiler) quoteApi.markSpoiler(quoteId) else quoteApi.unmarkSpoiler(quoteId)
    }

    override suspend fun saveCard(quoteId: Long, design: QuoteCardDesign): ApiResult<QuoteCardResponse> =
        safeApiCall { cardApi.save(quoteId, design) }.also { announce(quoteId, it) }

    override suspend fun uploadCardPhoto(quoteId: Long, jpeg: ByteArray): ApiResult<QuoteCardResponse> = safeApiCall {
        cardApi.savePhoto(quoteId, MultipartBody.Part.createFormData("image", "photo.jpg",
            jpeg.toRequestBody(JPEG.toMediaType())))
    }.also { announce(quoteId, it) }

    private fun announce(quoteId: Long, result: ApiResult<*>) {
        if (result is ApiResult.Success) changes.tryEmit(quoteId)
    }
}

val PageResponseQuoteResponse.isLastPage: Boolean
    get() = page >= totalPages - 1
