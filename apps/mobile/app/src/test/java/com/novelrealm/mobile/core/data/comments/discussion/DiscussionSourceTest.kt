package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.core.data.comments.post.PostCommentSource
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscussionSourceTest {
    @Test
    fun aSavedPostReplyKeepsItsGifMentionAndSpoilerForRetry() {
        val source = PostCommentSource(unusedApi(), 17, notificationRepository()) { false }
        val gif = GifResponse(180, "wave", "wave.jpg", "wave.gif", 320)
        val message = CommentMessage("Hello @Nox", listOf(8L), gif, spoiler = true)

        val request = source.request(message, parentId = 11)
        val saved = bookRefJson.encodeToString(source.requestSerializer, request)

        assertEquals(CreateChapterCommentRequest(body = "Hello @Nox", parentId = 11, mentionedUserIds = listOf(8L),
            gifId = "wave", gifPreviewUrl = "wave.jpg", gifUrl = "wave.gif", gifWidth = 320, gifHeight = 180,
            spoiler = true), bookRefJson.decodeFromString(source.requestSerializer, saved))
    }
}

internal class FakePostSource : PagedCommentSource {
    override val origin = DiscussionOrigin(Target.REPLY, "post-17")
    override val orders = listOf(CommentOrder.Newest, CommentOrder.Oldest)
    override val changes = MutableSharedFlow<Int?>(extraBufferCapacity = 1)

    val other = ThreadComment(10, 2, "Kaito", null, "Secret", spoiler = true, edited = true, mayRemove = true)
    val reply = ThreadComment(11, 5, "Nox", null, "A reply")
    val mine = ThreadComment(12, 1, "Mira", null, "My comment", mine = true)
    var roots = listOf(mine, other.copy(replies = listOf(reply)))
    val pages = mutableListOf<Pair<CommentOrder, Int>>()
    val requests = mutableListOf<Pair<CreateChapterCommentRequest, String>>()
    val removed = mutableListOf<Long>()
    val seen = mutableListOf<Long>()
    var offline = false
    var delayPage: CompletableDeferred<Unit>? = null

    override val edit: EditComment = { id, message ->
        ApiResult.Success(mine.copy(id = id, body = message.body, spoiler = message.spoiler, edited = true))
    }

    override suspend fun page(order: CommentOrder, page: Int, size: Int): ApiResult<DiscussionPage> {
        pages += order to page

        val ordered = if (order == CommentOrder.Newest) roots else roots.reversed()

        val snapshot = DiscussionPage(ordered.drop(page).take(1), page >= roots.lastIndex,
            roots.sumOf { 1L + it.replies.size })
        delayPage?.await()

        return ApiResult.Success(snapshot)
    }

    override suspend fun send(request: CreateChapterCommentRequest, key: String): ApiResult<ThreadComment> {
        requests += request to key

        return if (offline) ApiResult.Error(null, "Offline")
        else ApiResult.Success(mine.copy(id = 13, body = request.body.orEmpty(), spoiler = request.spoiler == true))
    }

    override suspend fun delete(id: Long): ApiResult<Unit> {
        removed += id

        return ApiResult.Success(Unit)
    }

    override suspend fun vote(id: Long, value: Int, active: Boolean) =
        ApiResult.Success(CommentVotesResponse(id, 0, 1, value))

    override suspend fun react(id: Long, emoji: String, active: Boolean) =
        ApiResult.Success(CommentReactionsResponse(id, listOf(emoji), listOf(EmojiTallyResponse(1, emoji))))

    override suspend fun reactors(id: Long) = ApiResult.Success(emptyList<ReactorResponse>())

    override suspend fun suggest(replyTo: Long?, query: String) =
        ApiResult.Success(listOf(mentionSuggestion(2, "Kaito")))

    override suspend fun markSeen(id: Long) {
        seen += id
    }
}
