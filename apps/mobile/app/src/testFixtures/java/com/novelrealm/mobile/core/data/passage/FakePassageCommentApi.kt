package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.PassageCommentApi
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.ReactToCommentRequest
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.client.model.UpdatePassageCommentRequest
import com.novelrealm.client.model.VoteOnCommentRequest
import com.novelrealm.mobile.core.data.anchor.AnchorTrio

/**
 * A [PassageCommentApi] that answers each call through its `on...` handler, which a test replaces to answer, record,
 * fail or wait. A call no test set up answers empty, or fails when it has no empty answer.
 */
class FakePassageCommentApi : PassageCommentApi {

    var onThread: suspend (blockIndex: Int) -> List<PassageCommentResponse> = { emptyList() }

    /** The anchors the thread requests named, null for a request by index only. */
    val threadAnchors = mutableListOf<AnchorTrio?>()

    /** The block indexes the thread requests named, in the same order. */
    val threadBlocks = mutableListOf<Int>()
    var onComment: suspend (CreatePassageCommentRequest) -> PassageCommentResponse =
        { throw UnsupportedOperationException() }
    var onUpdate: suspend (Long, UpdatePassageCommentRequest) -> PassageCommentResponse =
        { _, _ -> throw UnsupportedOperationException() }
    var onReactToComment: suspend (Long, ReactToCommentRequest) -> CommentReactionsResponse =
        { _, _ -> throw UnsupportedOperationException() }
    var onVoteOnComment: suspend (Long, VoteOnCommentRequest) -> CommentVotesResponse =
        { _, _ -> throw UnsupportedOperationException() }
    var onCommentReactors: suspend (Long) -> List<ReactorResponse> = { emptyList() }
    var onDelete: suspend (Long) -> Unit = {}

    override suspend fun thread(
        chapterId: Long,
        block: Int,
        hash: String?,
        prev: String?,
        next: String?,
    ): List<PassageCommentResponse> {
        threadAnchors += hash?.let { AnchorTrio(it, prev, next) }
        threadBlocks += block

        return onThread(block)
    }

    val submissionKeys = mutableListOf<String?>()

    override suspend fun comment(
        chapterId: Long,
        createPassageCommentRequest: CreatePassageCommentRequest,
        idempotencyKey: String?,
    ): PassageCommentResponse {
        submissionKeys += idempotencyKey

        return onComment(createPassageCommentRequest)
    }

    override suspend fun updatePassageComment(
        annotationId: Long,
        updatePassageCommentRequest: UpdatePassageCommentRequest,
    ): PassageCommentResponse = onUpdate(annotationId, updatePassageCommentRequest)

    override suspend fun reactToComment(
        annotationId: Long,
        reactToCommentRequest: ReactToCommentRequest,
    ): CommentReactionsResponse = onReactToComment(annotationId, reactToCommentRequest)

    override suspend fun commentReactors(annotationId: Long): List<ReactorResponse> = onCommentReactors(annotationId)

    override suspend fun voteOnComment(
        annotationId: Long,
        voteOnCommentRequest: VoteOnCommentRequest,
    ): CommentVotesResponse = onVoteOnComment(annotationId, voteOnCommentRequest)

    override suspend fun delete(annotationId: Long) = onDelete(annotationId)
}
