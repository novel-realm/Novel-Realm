package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.KSerializer

internal data class DiscussionOrigin(val kind: Target, val draftPlace: String, val chapterId: Long? = null) {
    val keepsDrafts: Boolean get() = chapterId == null || chapterId > 0
}

internal data class LocatedPage(val index: Int, val page: DiscussionPage)

internal data class DiscussionPage(
    val content: List<ThreadComment>,
    val last: Boolean,
    val total: Long? = null,
)

internal data class CommentMessage(
    val body: String,
    val mentionedUserIds: List<Long>,
    val gif: GifResponse?,
    val spoiler: Boolean,
)

internal typealias EditComment = suspend (Long, CommentMessage) -> ApiResult<ThreadComment>

/** The request type stays intact on disk so retries can reuse a key issued before an upgrade. */
internal interface DiscussionSource<R : Any> {
    val origin: DiscussionOrigin
    val requestSerializer: KSerializer<R>
    val orders: List<CommentOrder>
    val edit: EditComment
    val changes: Flow<Int?> get() = emptyFlow()
    val locate: (suspend (Long, CommentOrder, Int) -> ApiResult<LocatedPage?>)? get() = null

    suspend fun page(order: CommentOrder, page: Int, size: Int): ApiResult<DiscussionPage>

    suspend fun count(): Long? = null

    fun request(message: CommentMessage, parentId: Long?): R

    suspend fun send(request: R, key: String): ApiResult<ThreadComment>

    suspend fun delete(id: Long): ApiResult<Unit>

    suspend fun vote(id: Long, value: Int, active: Boolean): ApiResult<CommentVotesResponse>

    suspend fun suggest(replyTo: Long?, query: String): ApiResult<List<MentionSuggestionResponse>>

    suspend fun markSeen(id: Long) = Unit
}

internal interface ReadingReactions {
    suspend fun react(id: Long, emoji: String, active: Boolean): ApiResult<CommentReactionsResponse>

    suspend fun reactors(id: Long): ApiResult<List<ReactorResponse>>
}

/** The screen owns the state and its lifetime, even when the discussion is only part of that state. */
internal class DiscussionHost(
    val scope: CoroutineScope,
    val watchers: StateFlow<Int>,
    val current: () -> DiscussionUiState,
    val update: ((DiscussionUiState) -> DiscussionUiState) -> Unit,
)
