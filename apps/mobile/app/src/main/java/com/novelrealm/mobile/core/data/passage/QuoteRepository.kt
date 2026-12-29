package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.api.QuoteCardApi
import com.novelrealm.client.model.ChapterQuoteResponse
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.NovelQuoteCountResponse
import com.novelrealm.client.model.PageResponseQuoteResponse
import com.novelrealm.client.model.QuoteAnchorResponse
import com.novelrealm.client.model.QuoteCardDesign
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.mobile.core.data.anchor.alsoLogMismatch
import com.novelrealm.mobile.core.data.anchor.logAnchorMismatch
import com.novelrealm.mobile.core.data.carddesign.CardDesignServer
import com.novelrealm.mobile.core.data.chapterquotes.ChapterQuoteStore
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreation
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.core.data.quotecreation.QuoteSubmission
import com.novelrealm.mobile.core.data.quotecreation.QuoteSubmissions
import com.novelrealm.mobile.core.data.submission.settlesSubmission
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.isGone
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.network.writeFate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** The quotes of a page: the list of the server is numbered, page after page. */
internal const val QUOTES_PER_PAGE = 20

private const val JPEG = "image/jpeg"
private const val CHANGES_BUFFER = 16

internal data class QuoteChange(val id: Long, val deleted: Boolean = false)

/**
 * The quotes of the member and their cards. A quote carries the anchor of its passage, which the server refuses when
 * its own text hashes otherwise: [mismatchLog] receives that refusal. [onDeleted] learns of each quote gone, removed
 * on this phone or on another, for the posts that show it.
 */
class QuoteRepository internal constructor(
    private val quoteApi: QuoteApi,
    private val cardApi: QuoteCardApi,
    private val cache: ChapterQuoteStore? = null,
    internal val submissions: QuoteSubmissions = QuoteSubmissions(),
    private val mismatchLog: (String) -> Unit = ::logAnchorMismatch,
    onDeleted: (Long) -> Unit = {},
) : CardDesignServer {
    private val changes = MutableSharedFlow<QuoteChange>(extraBufferCapacity = CHANGES_BUFFER)

    /** A profile behind the reader or La Forge follows confirmed saves, card edits and deletions. */
    internal val changed: SharedFlow<QuoteChange> = changes.asSharedFlow()

    private val reportDeletion: suspend (Long) -> Unit = { id ->
        changes.emit(QuoteChange(id, deleted = true))
        onDeleted(id)
    }

    internal fun <T : Any> inChapter(chapterId: Long, prepare: suspend (List<ChapterQuoteResponse>) -> T): Flow<T> {
        val fetch = suspend {
            safeApiCall {
                submissions.settle(::send)
                quoteApi.listInChapter(chapterId)
            }
        }

        return cache?.observe(chapterId, fetch, reportDeletion, prepare)
            ?: flow { fetch().dataOrNull()?.let { emit(prepare(it)) } }
    }

    internal suspend fun keep(chapterId: Long, request: CreateQuoteRequest): ApiResult<QuoteCreation> {
        val first = send(submissions.open(chapterId, request))

        // The quote of an answer lost earlier was shown and deleted since: these words make another one.
        return if (first is ApiResult.Error && first.settlesSubmission) {
            send(submissions.open(chapterId, request))
        } else first
    }

    /** Sends the save, then shows its quote or, when the reader took it back meanwhile, deletes it. */
    private suspend fun send(submission: QuoteSubmission): ApiResult<QuoteCreation> {
        val owner = cache?.owner
        val result = safeApiCall { QuoteCreations.keep(quoteApi, submission) }
            .alsoLogMismatch(submission.chapterId, submission.request.blockIndex, mismatchLog)

        when (result) {
            is ApiResult.Error -> if (result.writeFate == WriteFate.Refused) submissions.close(submission)
            is ApiResult.Success -> {
                val (quote, created) = result.data
                val unwanted = { created && submissions.isCancelled(submission.chapterId, submission.request) }

                if (!unwanted()) {
                    cache?.created(owner, submission.request, quote)
                    changes.emit(QuoteChange(quote.id))
                }

                if (!unwanted() || delete(quote.id).writeFate != WriteFate.Later) submissions.close(submission)
            }
        }

        return result
    }

    /**
     * The collection, filtered and sorted by the server: the list is paged, so a filter or a sort applied by the app
     * would only reach the pages already loaded.
     */
    suspend fun list(filter: QuoteFilter, page: Int): ApiResult<PageResponseQuoteResponse> = safeApiCall {
        submissions.settle(::send)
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

    suspend fun counts(): ApiResult<List<NovelQuoteCountResponse>> = safeApiCall {
        submissions.settle(::send)
        quoteApi.counts()
    }

    /** The quote placed by the server on its text, with its anchor as stored for the app to place it on its own. */
    suspend fun anchor(quoteId: Long): ApiResult<QuoteAnchorResponse> = safeApiCall { quoteApi.anchor(quoteId) }

    suspend fun delete(quoteId: Long): ApiResult<Unit> {
        val owner = cache?.owner
        val remove = suspend {
            val result = safeApiCall { quoteApi.delete(quoteId) }

            if (result is ApiResult.Success || result is ApiResult.Error && result.isGone) {
                cache?.removed(owner, quoteId)
                reportDeletion(quoteId)
            }

            result
        }

        return cache?.whileRemoving(quoteId, remove) ?: remove()
    }

    /** Marks the quote as a spoiler, or takes the mark back; its publication follows. */
    suspend fun markSpoiler(quoteId: Long, spoiler: Boolean): ApiResult<Unit> = safeApiCall {
        if (spoiler) quoteApi.markSpoiler(quoteId) else quoteApi.unmarkSpoiler(quoteId)
    }

    override suspend fun saveCard(quoteId: Long, design: QuoteCardDesign): ApiResult<QuoteCardResponse> =
        save(quoteId) { cardApi.save(quoteId, design) }

    override suspend fun uploadCardPhoto(quoteId: Long, jpeg: ByteArray): ApiResult<QuoteCardResponse> = save(quoteId) {
        cardApi.savePhoto(quoteId, MultipartBody.Part.createFormData("image", "photo.jpg",
            jpeg.toRequestBody(JPEG.toMediaType())))
    }

    private suspend fun save(quoteId: Long, send: suspend () -> QuoteCardResponse): ApiResult<QuoteCardResponse> {
        val owner = cache?.owner
        val result = safeApiCall(send)

        if (result is ApiResult.Success) {
            cache?.savedCard(owner, quoteId, result.data)
            changes.emit(QuoteChange(quoteId))
        }

        return result
    }
}

val PageResponseQuoteResponse.isLastPage: Boolean
    get() = page >= totalPages - 1
