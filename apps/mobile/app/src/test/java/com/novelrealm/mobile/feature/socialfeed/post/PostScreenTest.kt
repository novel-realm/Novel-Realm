package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialReplyResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.feature.socialfeed.interaction.PostViewModel
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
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
    private val reply = SocialReplyResponse(original.author, "The twist", 15, true, original.publishedAt, true)
    private val replyReads = mutableListOf<Boolean>()
    private val reveals = mutableListOf<Long>()

    @Test
    fun tappingReplyWaitsForTheReaderToLiftTheMarkBeforeLoadingAndFocusing() {
        show(original)
        compose.onNodeWithText("The ending").assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.feed_hidden_replies_message)).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_comment_reply_label)).performClick()
        assertClosed()

        reveal()

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(listOf(false), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    @Test
    fun theReplyFieldKeepsFocusWhileTheConversationIsLoading() {
        val loading = CompletableDeferred<Unit>()
        show(original, PostRoute(original.id, focusReply = true), loading)

        reveal()

        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertIsFocused()

        loading.complete(Unit)

        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun replyFromTheFeedWaitsForTheGateEvenOnAWithdrawnPost() {
        show(original.withoutPublication().copy(spoilerHidden = true), PostRoute(original.id, focusReply = true))
        assertClosed()

        reveal()

        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(listOf(true), replyReads)
        assertEquals(listOf(original.id), reveals)
    }

    @Test
    fun removingAMarkedPostLeavesItsRepliesHiddenUntilTheReaderRevealsThem() {
        show(original.withoutPublication(), PostRoute(original.id, focusReply = true))
        assertClosed()

        reveal()

        compose.onNodeWithText("The ending").assertDoesNotExist()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(listOf(false), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    @Test
    fun anExplicitRevealInTheFeedAlsoOpensTheMarkedDiscussion() {
        show(original, PostRoute(original.id, revealed = true))

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        assertEquals(listOf(true), replyReads)
        assertEquals(listOf(original.id), reveals)
    }

    @Test
    fun theAuthorCanReadAndAnswerTheirOwnMarkedPostImmediately() {
        show(original.copy(mine = true))

        compose.onNodeWithText("The ending").assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        assertEquals(listOf(false), replyReads)
    }

    private fun assertClosed() {
        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(emptyList<Boolean>(), replyReads)
        assertEquals(emptyList<Long>(), reveals)
    }

    private fun reveal() {
        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()
    }

    private fun show(row: SocialPostResponse, route: PostRoute = PostRoute(row.id),
        loading: CompletableDeferred<Unit>? = null) {
        val feed = object : SocialFeedApi by unusedApi<SocialFeedApi>() {
            override suspend fun post(id: Long) = row

            override suspend fun reveal(id: Long): SocialPostResponse {
                reveals += id

                return row.copy(spoilerHidden = false)
            }
        }

        val replies = object : PostConversationApi by unusedApi<PostConversationApi>() {
            override suspend fun replies(id: Long, reveal: Boolean?, cursor: String?, limit: Int?):
                CursorPageResponseSocialReplyResponse {
                replyReads += reveal == true
                loading?.await()

                return CursorPageResponseSocialReplyResponse(listOf(reply), null)
            }
        }

        val members = MemberApiFixture()
        val posts = SocialPublicationRepository(feed, replies, unusedApi(), unusedApi(), unusedApi())
        val navigation = PostNavigation(FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })) {}
        screen.provide(PostViewModel::class.java, PostViewModel(posts, members.relationships))
        screen.show { PostScreen(route, navigation) }
    }
}
