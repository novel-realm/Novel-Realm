package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.PageResponseChapterCommentResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.feature.socialfeed.interaction.postDiscussion
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.ui.lifecycle.Arrival
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class PostScreenTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val original = socialPost(7, text = "The ending").copy(spoiler = true, replyCount = 1)
    private val reply = chapterComment(15, "The twist").copy(userId = 2, pseudo = "Mira", mine = true)
    private var answers = listOf(reply)
    private val prompt get() = compose.activity.getString(R.string.ui_composer_add_hint)
    private var broken = true
    private val replyReads = mutableListOf<Boolean>()
    private val reveals = mutableListOf<Long>()
    private val onPost = mutableStateOf(true)

    @Test
    fun returningToAPostShowsTheLatestReplyWithoutWaitingForTheNextPoll() {
        show(original.copy(spoiler = false))
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()

        compose.runOnIdle { onPost.value = false }
        answers = listOf(reply.copy(body = "Corrected ending", edited = true))
        compose.runOnIdle { onPost.value = true }

        compose.onNodeWithText("Corrected ending").assertIsDisplayed()
        assertEquals(2, replyReads.size)
    }

    @Test
    fun tappingCommentsWaitsForTheReaderToLiftTheMarkBeforeLoading() {
        show(original)
        compose.onNodeWithText("The ending").assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_comment_reply_label)).performClick()
        assertClosed()

        reveal()

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
        assertEquals(listOf(false), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    @Test
    fun thePromptBecomesAnInlineEditorWithoutCoveringTheDiscussion() {
        show(original.copy(spoiler = false))
        compose.onNodeWithText(prompt).performClick()

        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
    }

    @Test
    fun aMarkedPostTakesNoHeartAndLeavesTheAppOnlyOnceRevealed() {
        val like = compose.activity.getString(R.string.ui_post_like_description)
        val share = compose.activity.getString(R.string.common_share)
        show(original)
        compose.onNodeWithContentDescription(like).assertIsNotEnabled()
        compose.onNodeWithContentDescription(share).assertDoesNotExist()

        reveal()

        compose.onAllNodesWithContentDescription(like)[0].assertIsEnabled()
        compose.onNodeWithContentDescription(share).assertIsDisplayed()
    }

    @Test
    fun theCommentBarStaysVisibleWhileTheConversationLoads() {
        val loading = CompletableDeferred<Unit>()
        show(original, PostRoute(original.id, focusReply = true), loading)

        reveal()

        compose.onNodeWithText(requireNotNull(reply.body)).assertDoesNotExist()
        compose.onNodeWithText(prompt).assertIsDisplayed()

        loading.complete(Unit)

        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
    }

    @Test
    fun replyFromTheFeedWaitsForTheGateEvenOnAWithdrawnPost() {
        show(original.withoutPublication().copy(spoilerHidden = true), PostRoute(original.id, focusReply = true))
        assertClosed()

        reveal()

        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
        assertEquals(listOf(true), replyReads)
        assertEquals(listOf(original.id), reveals)
    }

    @Test
    fun removingAMarkedPostLeavesItsRepliesHiddenUntilTheReaderRevealsThem() {
        show(original.withoutPublication(), PostRoute(original.id, focusReply = true))
        assertClosed()

        reveal()

        compose.onNodeWithText("The ending").assertDoesNotExist()
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
        assertEquals(listOf(false), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    @Test
    fun anExplicitRevealInTheFeedAlsoOpensTheMarkedDiscussion() {
        show(original, PostRoute(original.id, revealed = true))

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
        assertEquals(listOf(true), replyReads)
        assertEquals(listOf(original.id), reveals)
    }

    @Test
    fun theAuthorCanReadAndAnswerTheirOwnMarkedPostImmediately() {
        show(original.copy(mine = true))

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
        compose.onNodeWithText(prompt).assertIsDisplayed()
        assertEquals(listOf(false), replyReads)
    }

    @Test
    fun aNotificationLeadingToThePostShownReadsItAgainOnce() {
        val asked = MutableStateFlow(false)
        show(original.copy(mine = true), navigation = navigation(ReadAgain(asked) { asked.value = false }))
        assertEquals(1, replyReads.size)

        asked.value = true
        compose.waitForIdle()

        assertEquals(2, replyReads.size)
        assertEquals(false, asked.value)
    }

    @Test
    fun aNotificationOfAReplyIsHeardOnceItsPostHasReadItsReplies() {
        val asked = MutableStateFlow<Long?>(reply.id)
        val loading = CompletableDeferred<Unit>()
        show(original.copy(mine = true), loading = loading,
            navigation = navigation(arrival = Arrival(asked) { asked.value = null }))

        assertEquals(reply.id, asked.value)

        loading.complete(Unit)
        compose.waitForIdle()

        assertEquals(null, asked.value)
        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
    }

    @Test
    fun aPostWithNoReplySaysSoOnceItsRepliesWereRead() {
        val loading = CompletableDeferred<Unit>()
        val empty = compose.activity.getString(R.string.reader_comment_empty)
        answers = emptyList()
        show(original.copy(mine = true), loading = loading)

        compose.onNodeWithText(empty).assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.kit_loading_state)).assertIsDisplayed()

        loading.complete(Unit)

        compose.onNodeWithText(empty).assertIsDisplayed()
    }

    @Test
    fun repliesThatFailOfferTheirRetryUnderThePost() {
        val loading = CompletableDeferred<Unit>()
        show(original.copy(mine = true), loading = loading)
        loading.completeExceptionally(IOException("offline"))

        compose.onNodeWithText(requireNotNull(reply.body)).assertDoesNotExist()
        compose.onNodeWithText("The ending").assertIsDisplayed()

        broken = false
        compose.onNodeWithText(compose.activity.getString(R.string.common_retry)).performClick()

        compose.onNodeWithText(requireNotNull(reply.body)).assertIsDisplayed()
    }

    @Test
    fun theConfirmationOfABlockLeavesTheRepliesWhereTheyAre() {
        val texts = compose.activity
        answers = (40L downTo 1L).map { reply.copy(id = it, body = "Reply $it") }
        show(original.copy(spoiler = false))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reply 3"))

        compose.onNodeWithContentDescription(texts.getString(R.string.feed_post_actions_description)).performClick()
        compose.onNodeWithText(texts.getString(R.string.feed_block_member_label, original.author.pseudo))
            .performClick()
        compose.onNodeWithText(texts.getString(R.string.common_cancel)).performClick()

        compose.onNodeWithText("Reply 3").assertIsDisplayed()
    }

    private fun assertClosed() {
        compose.onNodeWithText(requireNotNull(reply.body)).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(emptyList<Boolean>(), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    private fun reveal() {
        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()
    }

    private fun show(row: SocialPostResponse, route: PostRoute = PostRoute(row.id),
        loading: CompletableDeferred<Unit>? = null, navigation: PostNavigation = navigation()) {
        val feed = object : SocialFeedApi by unusedApi<SocialFeedApi>() {
            override suspend fun post(id: Long, preview: Boolean?) = row

            override suspend fun reveal(id: Long) = row.copy(spoilerHidden = false).also { reveals += id }
        }

        val comments = object : PostCommentApi by unusedApi<PostCommentApi>() {
            override suspend fun list(id: Long, sort: String?, page: Int?, size: Int?, reveal: Boolean?):
                PageResponseChapterCommentResponse {
                replyReads += reveal == true

                if (broken) loading?.await()

                return chapterCommentPage(answers, total = answers.size.toLong())
            }
        }

        val members = MemberApiFixture()
        val posts = SocialPublicationRepository(feed, unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val viewer = PostViewer(members.relationships, members.members)

        screen.provide(PostViewModel::class.java, PostViewModel(posts, viewer, postDiscussion(comments)))
        screen.show {
            val saved = rememberSaveableStateHolder()

            if (onPost.value) saved.SaveableStateProvider(route.postId) { PostScreen(route, navigation) }
        }
    }

    private fun navigation(readAgain: ReadAgain = ReadAgain.Never, arrival: Arrival = Arrival.None) =
        PostNavigation(FeedNavigation({}, {}, {}, {}, {}, { _, _ -> }), {}, readAgain, arrival)
}
