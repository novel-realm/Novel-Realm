package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.PostCommentLocationResponse
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.Target
import com.novelrealm.client.model.UpdateChapterCommentRequest
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.comments.post.PostDiscussionStore
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.replyIn
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

internal fun postDiscussion(api: PostCommentApi, drafts: DraftFolder? = null): PostDiscussionStore {
    val composer = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()),
        CoroutineScope(Dispatchers.Main.immediate), signedInGifFavorites())

    return PostDiscussionStore(api, composer, drafts, notificationRepository(), KeyedLocks())
}

internal class PostDiscussionStoreTest : PostViewModelTestBase() {
    private val child = chapterComment(41, "Reply").copy(userId = 42, pseudo = "Kaito", removable = true)
    private var root = chapterComment(40, "Root").copy(replies = listOf(child))
    private val requests = mutableListOf<Pair<String?, Int?>>()
    private val written = mutableListOf<CreateChapterCommentRequest>()
    private var key: String? = null
    private var edited: UpdateChapterCommentRequest? = null
    private var inaccessible = false
    private var location = post.id
    private val published = reply.copy(spoiler = true)
    private val api = object : PostCommentApi by unusedApi() {
        override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?) =
            chapterCommentPage(listOf(when (page) {
                0 -> root
                12 -> chapterComment(300).copy(replies = listOf(chapterComment(301)))
                else -> chapterComment(100L + requireNotNull(page))
            }), requireNotNull(page), 14, 84L).also { requests += sort to page }

        override suspend fun locate(id: Long, sort: String?, size: Int?, reveal: Boolean?):
            PostCommentLocationResponse {
            if (inaccessible) throw IOException("offline")

            if (id != 301L) throw HttpException(Response.error<Unit>(HTTP_NOT_FOUND, "".toResponseBody()))

            return PostCommentLocationResponse(chapterComment(id), 12, location, 300L, requireNotNull(size))
        }

        override suspend fun create(id: Long, createChapterCommentRequest: CreateChapterCommentRequest,
            idempotencyKey: String?, reveal: Boolean?): ChapterCommentResponse {
            key = idempotencyKey
            written += createChapterCommentRequest

            if (inaccessible) throw IOException("Lost confirmation")

            return published
        }

        override suspend fun update(id: Long, updateChapterCommentRequest: UpdateChapterCommentRequest,
            reveal: Boolean?): ChapterCommentResponse {
            edited = updateChapterCommentRequest

            return published.copy(edited = true, spoiler = false, body = updateChapterCommentRequest.body)
        }

        override suspend fun delete(id: Long) {
            removedReplies += id
        }
    }

    private lateinit var page: PostViewModel
    private val state get() = page.uiState.value.discussion

    private fun open() {
        offline = false
        page = PostViewModel(posts, viewer, postDiscussion(api, drafts))
        page.onAction(PostAction.Read(post.id, true))
    }

    private fun send(action: DiscussionAction) = page.onAction(PostAction.Comment(action))

    @Test
    fun aSpoilerChosenBeforeTypingFollowsOnlyItsReplyAcrossTargetsAndReopening() {
        open()

        val reply = state.threads.single().replyIn(root.id)
        val other = state.threads.single().replies.single().replyIn(root.id)

        send(reply)
        send(DiscussionAction.ToggleSpoiler)
        assertFalse(state.canSend)

        send(other)
        assertFalse(state.spoiler)
        send(reply)
        assertTrue(state.spoiler)

        open()
        assertEquals(root.id, state.addressedId)
        assertTrue(state.spoiler)
        assertFalse(state.canSend)

        send(DiscussionAction.ToggleSpoiler)
        open()
        assertFalse(state.spoiler)
    }

    @Test
    fun aReplyToASpoilerLeftUntouchedOrErasedNeverChoosesWhoTheNextCommentAnswers() {
        root = root.copy(replies = listOf(child.copy(spoiler = true)))
        open()

        val reply = state.threads.single().replies.single().replyIn(root.id)
        send(reply)
        assertTrue(state.spoiler)
        send(DiscussionAction.CloseComposer)
        assertNull(state.addressedId)

        send(reply)

        val start = state.draft
        send(DiscussionAction.ChangeDraft(start + "a"))
        send(DiscussionAction.ChangeDraft(start))

        open()
        assertNull(state.addressedId)
        assertFalse(state.spoiler)
    }

    @Test
    fun retryingACommentNowOnAnOlderPageKeepsItsKeyAndDoesNotCountItTwice() {
        open()
        send(DiscussionAction.ChangeDraft("draft"))
        send(DiscussionAction.ToggleSpoiler)
        inaccessible = true
        send(DiscussionAction.Send)
        assertNotNull(state.sendError)

        val original = requireNotNull(key)
        inaccessible = false
        open()
        assertFalse(state.holds(published.id))

        send(DiscussionAction.Send)

        assertEquals(List(2) { CreateChapterCommentRequest(body = "draft", spoiler = true) }, written)
        assertEquals(original, key)
        assertEquals("", state.draft)
        assertEquals(84L, page.uiState.value.post?.replyCount)
    }

    @Test
    fun aReplyAwaitingConfirmationBeforeTheUpgradeKeepsItsKey() {
        folder.newFolder("1").resolve("post-${post.id}").writeText(
            """{"draft":{"text":"First"},"pending":{"request":{"body":"First"},"key":"old-reply"}}""")

        open()
        assertEquals("First", state.draft)
        send(DiscussionAction.Send)

        assertEquals("old-reply", key)
        assertEquals(CreateChapterCommentRequest(body = "First"), written.single())
    }

    @Test
    fun aNotificationJumpsToThePageOfTheReplyInTheCurrentOrderAndCanReadEitherWay() {
        open()
        send(DiscussionAction.Order(CommentOrder.Discussed))
        send(DiscussionAction.Reveal(301))

        assertEquals(listOf("recent" to 0, "discussed" to 0, "discussed" to 12), requests)
        assertEquals(301L, state.highlightedCommentId)
        assertEquals(12, state.firstPage)
        assertEquals(84L, page.uiState.value.post?.replyCount)

        send(DiscussionAction.LoadPrevious)
        send(DiscussionAction.LoadMore)

        assertEquals(listOf(111L, 300L, 113L), state.threads.map { it.id })
        assertEquals(11, state.firstPage)
        assertTrue(state.endReached)
    }

    @Test
    fun aGoneCommentAndOneFromAnotherPostLeaveTheDiscussionInPlace() {
        open()
        send(DiscussionAction.Reveal(800))

        assertTrue(state.commentMissing)
        assertNull(state.highlightedCommentId)

        location = 9
        send(DiscussionAction.Reveal(301))

        assertTrue(state.commentMissing)
        assertEquals(listOf("recent" to 0), requests)
        assertEquals(root.id, state.threads.single().id)

        send(DiscussionAction.Reveal(child.id))
        assertFalse(state.commentMissing)
        assertEquals(child.id, state.highlightedCommentId)
    }

    @Test
    fun anUnreachableCommentIsNotDeclaredGone() {
        open()
        inaccessible = true
        send(DiscussionAction.Reveal(301))

        assertFalse(state.commentMissing)
        assertNotNull(state.actionError)
        assertFalse(state.isLoadingMore)
        assertEquals(root.id, state.threads.single().id)
    }

    @Test
    fun anAnswerAddressesTheReplyAndAnEditCanLiftItsVeil() {
        open()
        send(state.threads.single().replies.single().replyIn(root.id))
        assertEquals("@Kaito ", state.draft)

        send(DiscussionAction.ChangeDraft("@Kaito Answer"))
        send(DiscussionAction.ToggleSpoiler)
        send(DiscussionAction.Send)

        assertFalse(key.isNullOrBlank())
        assertEquals(CreateChapterCommentRequest(body = "@Kaito Answer", parentId = child.id,
            mentionedUserIds = listOf(42L), spoiler = true), written.single())
        assertEquals(85L, page.uiState.value.post?.replyCount)
        assertEquals(published.id, state.highlightedCommentId)

        send(DiscussionAction.StartEdit(state.threads.single().replies.last(), root.id))
        assertTrue(state.spoiler)
        send(DiscussionAction.ToggleSpoiler)
        send(DiscussionAction.ChangeDraft("Revised"))
        send(DiscussionAction.Send)

        val saved = state.threads.single().replies.last()
        assertEquals(false, edited?.spoiler)
        assertEquals("Revised", saved.body)
        assertFalse(saved.spoiler)
        assertTrue(saved.edited)
        assertEquals(85L, page.uiState.value.post?.replyCount)
    }

    @Test
    fun aReportedCommentStaysHiddenAcrossAPageRead() = runTest {
        open()
        members.relationships.report(child.id, ReportReason.SPAM, Target.REPLY)

        assertEquals(listOf(child.id), members.reportedPostComments)
        assertFalse(state.holds(child.id))
        assertTrue(state.holds(root.id))
        assertEquals(83L, page.uiState.value.post?.replyCount)
        assertEquals(2, requests.size)
    }

    @Test
    fun thePostAuthorMayRemoveAnotherPersonsReplyOnlyWhenGrantedByTheServer() {
        open()
        send(DiscussionAction.Delete(root.id))
        assertTrue(state.removals.isEmpty())

        send(DiscussionAction.Delete(child.id))
        assertFalse(page.uiState.value.withPendingRemovals().discussion.holds(child.id))
        send(DiscussionAction.FinishRemoval(state.removals.single().notice.id, true))

        assertTrue(state.holds(child.id))
        assertTrue(removedReplies.isEmpty())

        send(DiscussionAction.Delete(child.id))
        send(DiscussionAction.FinishRemoval(state.removals.single().notice.id, false))
        assertEquals(listOf(child.id), removedReplies)
        assertFalse(state.holds(child.id))
    }
}
