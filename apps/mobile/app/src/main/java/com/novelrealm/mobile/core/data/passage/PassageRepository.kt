package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.PassageActivityApi
import com.novelrealm.client.api.PassageCommentApi
import com.novelrealm.client.model.ChapterActivityResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.PassageReactionResponse
import com.novelrealm.client.model.ReactToCommentRequest
import com.novelrealm.client.model.ReactToPassageRequest
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.client.model.UpdatePassageCommentRequest
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.anchor.alsoLogMismatch
import com.novelrealm.mobile.core.data.anchor.logAnchorMismatch
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall

/** An emoji the reader wants on a passage, or no longer when not [active]: sent twice, it counts once. */
data class EmojiGesture(val emoji: String, val active: Boolean)

/**
 * The reactions and comments attached to a passage (a block) of a chapter. The activity of every block comes in one
 * call, a chapter often having fifty paragraphs scrolled past in one gesture; a thread loads only when it is opened.
 * A reaction and a comment carry the anchor of their paragraph; an older server refused one its own text hashes
 * otherwise, which [mismatchLog] receives.
 */
class PassageRepository(
    private val passageActivityApi: PassageActivityApi,
    private val passageCommentApi: PassageCommentApi,
    private val mismatchLog: (String) -> Unit = ::logAnchorMismatch,
) {

    /** The activity of the last chapters, which the panel of the text draws while it asks for it again. */
    val activities = PassageActivityMemory { chapterId -> safeApiCall { passageActivityApi.activity(chapterId) } }

    /** Always a new request, which [activities] then holds. */
    suspend fun activity(chapterId: Long): ApiResult<ChapterActivityResponse> = activities.fetch(chapterId)

    /**
     * The thread of the paragraph at [blockIndex], made of the comments written on each of [anchors], oldest first: a
     * paragraph edited since keeps the comments of its former text. Each passage is named as stored, by the index it
     * was written at too, which tells identical lines apart. Without an anchor, the server finds the comments of the
     * paragraph it holds at [blockIndex].
     */
    suspend fun thread(
        chapterId: Long,
        blockIndex: Int,
        anchors: List<StoredAnchor>,
    ): ApiResult<List<PassageCommentResponse>> {
        val threads = anchors.ifEmpty { listOf(null) }.map { anchor ->
            safeApiCall {
                passageCommentApi.thread(chapterId, anchor?.blockIndex ?: blockIndex, anchor?.textHash,
                    anchor?.previousHash, anchor?.nextHash)
            }
        }

        val failure = threads.filterIsInstance<ApiResult.Error>().firstOrNull()
        val comments = threads.flatMap { it.dataOrNull().orEmpty() }
        val merged = if (threads.size == 1) comments else comments.distinctBy { it.id }.oldestFirst()

        return failure ?: ApiResult.Success(merged)
    }

    suspend fun comment(chapterId: Long, request: CreatePassageCommentRequest,
        key: String): ApiResult<PassageCommentResponse> =
        safeApiCall { passageCommentApi.comment(chapterId, request, key) }
            .alsoLogMismatch(chapterId, request.blockIndex, mismatchLog)

    suspend fun react(
        chapterId: Long,
        blockIndex: Int,
        gesture: EmojiGesture,
        anchor: AnchorTrio?,
    ): ApiResult<PassageReactionResponse> {
        val request = ReactToPassageRequest(blockIndex, gesture.emoji, active = gesture.active,
            nextHash = anchor?.nextHash, prevHash = anchor?.previousHash, textHash = anchor?.textHash)

        return safeApiCall { passageActivityApi.react(chapterId, request) }
            .alsoLogMismatch(chapterId, blockIndex, mismatchLog)
    }

    /**
     * Puts or takes back an emoji on each passage of [targets], named as stored, or on the paragraph at [blockIndex] by
     * its index alone without one: one answer per request.
     */
    suspend fun react(
        chapterId: Long,
        blockIndex: Int,
        gesture: EmojiGesture,
        targets: List<StoredAnchor>,
    ): List<ApiResult<PassageReactionResponse>> =
        if (targets.isEmpty()) listOf(react(chapterId, blockIndex, gesture, anchor = null))
        else targets.map { react(chapterId, it.blockIndex, gesture, it.trio) }

    /** Puts the emoji on the comment, or takes it back when not [active]: sent twice, it counts once. */
    suspend fun reactToComment(annotationId: Long, emoji: String, active: Boolean):
        ApiResult<CommentReactionsResponse> =
        safeApiCall { passageCommentApi.reactToComment(annotationId, ReactToCommentRequest(emoji, active)) }

    /** Who put which emoji on the comment of a passage, newest first. */
    suspend fun commentReactors(annotationId: Long): ApiResult<List<ReactorResponse>> =
        safeApiCall { passageCommentApi.commentReactors(annotationId) }

    /** Votes this way, or takes that vote back when not [active]: sent twice, it counts once. */
    suspend fun voteComment(annotationId: Long, value: Int, active: Boolean): ApiResult<CommentVotesResponse> =
        safeApiCall { passageCommentApi.voteOnComment(annotationId, VoteOnCommentRequest(value, active)) }

    suspend fun update(id: Long, request: UpdatePassageCommentRequest): ApiResult<PassageCommentResponse> =
        safeApiCall { passageCommentApi.updatePassageComment(id, request) }

    suspend fun delete(annotationId: Long): ApiResult<Unit> = safeApiCall { passageCommentApi.delete(annotationId) }

    companion object {
        /** Must stay equal to the API's `MAX_BODY_LENGTH` of a passage comment. */
        const val MAX_BODY_LENGTH = 1_000
    }
}

/** The server numbers the comments as they are written: the smaller number is the older comment. */
private fun List<PassageCommentResponse>.oldestFirst(): List<PassageCommentResponse> = sortedBy { it.id }
