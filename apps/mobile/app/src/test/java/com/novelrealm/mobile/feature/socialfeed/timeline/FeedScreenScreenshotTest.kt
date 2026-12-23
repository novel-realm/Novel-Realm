package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.PostContentResponse
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBar
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.navigation.NavigationBar
import com.novelrealm.mobile.core.designsystem.navigation.NavigationDestination
import com.novelrealm.mobile.core.designsystem.navigation.NavigationItems
import com.novelrealm.mobile.core.ui.activity.ArticleEvents
import com.novelrealm.mobile.feature.socialfeed.post.FocusedPost
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Fil on « Abonnements », with a note on a book, a review and a plain note, and the search of its bar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class FeedScreenScreenshotTest {
    @get:Rule val screenshots = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun aDeletedPostOffersOnlyTheDiscussionEvenWithCachedAuthorDetails() {
        val original = socialPost(1, text = "Withdrawn words")
        val marker = original.copy(deleted = true, spoiler = true, mine = false, replyCount = 2)
        val compose = screenshots.compose
        val resources = compose.activity.resources
        var replies = 0
        val events = ArticleEvents({}, {}, {}, {}, {}, {}, reply = { replies++ }, share = {}, send = {})

        screenshots.show { FocusedPost(marker, events) }

        compose.onNodeWithText(resources.getString(R.string.feed_post_deleted_message)).assertIsDisplayed()
        compose.onNodeWithText(original.author.pseudo).assertDoesNotExist()
        compose.onNodeWithText("Withdrawn words").assertDoesNotExist()
        compose.onNodeWithText(resources.getString(R.string.kit_spoiler_reveal_label)).assertIsDisplayed()
        compose.onNodeWithContentDescription(resources.getString(R.string.ui_post_like_description))
            .assertDoesNotExist()
        compose.onNodeWithContentDescription(resources.getString(R.string.common_share)).assertDoesNotExist()
        compose.onNodeWithContentDescription(resources.getString(R.string.common_send_in_message)).assertDoesNotExist()
        compose.onNodeWithContentDescription(resources.getString(R.string.ui_comment_reply_label)).performClick()
        compose.runOnIdle { assertEquals(1, replies) }
    }

    @Test
    fun aDeletedPostKeepsTheGateThatProtectsItsReplies() {
        val marker = socialPost(1).copy(deleted = true, mine = false, spoilerHidden = true, replyCount = 1)
        val compose = screenshots.compose
        val resources = compose.activity.resources
        var reveals = 0
        val events = ArticleEvents({}, {}, {}, { reveals++ }, {}, {})

        screenshots.show { FocusedPost(marker, events) }

        compose.onNodeWithText(resources.getString(R.string.feed_hidden_replies_message)).assertIsDisplayed()
        compose.onNodeWithText(resources.getString(R.string.kit_spoiler_reveal_label)).performClick()
        compose.runOnIdle { assertEquals(1, reveals) }
    }

    @Test
    fun removingTheReviewKeepsItsCaptionAndThePostActions() {
        val post = socialPost(2, kind = SocialPostKind.REVIEW, text = "Caption")
        val detached = post.copy(attachmentDeleted = true, content = post.content?.copy(reviewText = "Old review"))
        val compose = screenshots.compose
        val resources = compose.activity.resources

        screenshots.show { FocusedPost(detached, ArticleEvents({}, {}, {}, {}, {}, {})) }

        compose.onNodeWithText(resources.getString(R.string.feed_review_deleted_message)).assertIsDisplayed()
        compose.onNodeWithText("Caption").assertIsDisplayed()
        compose.onNodeWithText("Old review").assertDoesNotExist()
        compose.onNodeWithContentDescription(resources.getString(R.string.ui_post_like_description))
            .assertIsDisplayed()
    }

    @Test
    fun aDeletedReaderKeepsTheirPostWithANeutralLabelAndNoProfileLink() {
        val post = socialPost(1, text = "Chapter twelve")
        val anonymous = post.copy(author = post.author.copy(deleted = true))
        val compose = screenshots.compose
        val label = compose.activity.getString(R.string.common_deleted_account_label)

        screenshots.show { FocusedPost(anonymous, ArticleEvents({}, {}, {}, {}, {}, {})) }

        compose.onNodeWithText("Chapter twelve").assertIsDisplayed()
        compose.onNodeWithText(label).assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText(post.author.pseudo).assertDoesNotExist()
    }

    private val book = PostBookResponse(author = "Iris Valen", chapterId = 12, chapterNumber = 12,
        chapterTitle = "Le retour", coverImageUrl = "cover", novelId = 1, title = "Les Marées d’Ardent",
        chapterRef = null, novelRef = null)

    private val posts = listOf(
        socialPost(3, "2024-11-02T18:30:00Z", text = "Ce chapitre douze, quelle claque. La scène du ponton !")
            .copy(author = SocialActorResponse(avatarUrl = null, id = 2, pseudo = "Maëlle"), book = book,
                reactionCount = 24, replyCount = 5),
        socialPost(2, "2024-10-28T08:15:00Z", SocialPostKind.REVIEW).copy(
            author = SocialActorResponse(avatarUrl = null, id = 3, pseudo = "Yanis"),
            book = book.copy(chapterId = null, chapterNumber = null,
                chapterTitle = null),
            content = PostContentResponse(card = null, media = emptyList(), quoteId = null, quotedText = null,
                rating = 4, reviewId = 9, reviewText = "Une ville portuaire qu’on sent respirer, des personnages " +
                    "qui doutent. Le dernier tiers traîne un peu, mais la fin rattrape tout.", text = null),
            reactionCount = 8),
        socialPost(1, "2024-10-20T21:40:00Z", text = "Quelqu’un a un conseil de lecture pour l’hiver ?")
            .copy(author = SocialActorResponse(avatarUrl = null, id = 4, pseudo = "Lou"), replyCount = 11),
    )

    @Test
    fun theFollowingTabShowsItsPosts() {
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })

        screenshots.capture("feed", { screenshots.compose.onAllNodes(hasText(posts.last().content?.text.orEmpty()))
            .fetchSemanticsNodes().isNotEmpty() }) {
            FeedScreen(navigation, following = model(community = false), community = model(community = true))
        }
    }

    @Test
    fun theSearchOfTheBarOpensTheSearchForReaders() {
        var searches = 0
        val navigation = FeedNavigation({ searches++ }, {}, {}, {}, {}, { _, _ -> })
        val compose = screenshots.compose
        screenshots.show { FeedScreen(navigation, following = model(community = false), community = model(true)) }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.feed_search_readers_description))
            .performClick()

        compose.runOnIdle { assertEquals(1, searches) }
    }

    @Test
    fun turningThePageSendsTheRemovalAnnouncedOnTheTabLeft() {
        val withdrawn = mutableListOf<Long>()
        val publications = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
            override suspend fun withdraw(id: Long) { withdrawn += id }
        }

        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })
        val following = model(community = false, publications = publications)
        val post = posts.first { it.replyCount == 0L }
        val compose = screenshots.compose
        val removed = compose.activity.getString(R.string.feed_post_deleted_message)
        screenshots.show { FeedScreen(navigation, following = following, community = model(community = true)) }

        compose.runOnIdle { following.onAction(FeedAction.Delete(post)) }
        compose.onNodeWithText(removed).assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList<Long>(), withdrawn) }

        compose.onNodeWithText(compose.activity.getString(FeedScope.Community.label), useUnmergedTree = true)
            .performClick()

        compose.onNodeWithText(removed).assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(post.id), withdrawn) }
    }

    @Test
    fun scrollingTheFeedDownHidesTheBottomBarAndScrollingUpBringsItBack() {
        val bar = NrHidingBarState()
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> }, bottomBar = bar)
        val older = (4L..15L).map { id ->
            socialPost(id, "2024-10-${id.toString().padStart(2, '0')}T09:00:00Z", text = "Note $id du fil")
        }

        val compose = screenshots.compose
        screenshots.show {
            NrScreen(NrFrame.Tab(bottomBar = { NrHidingBar({ bar.hidden }, Modifier.testTag(BAR)) { TabBar() } })) {
                FeedScreen(navigation, Modifier.padding(it), following = model(false, posts + older),
                    community = model(true))
            }
        }

        compose.waitUntil(LOAD_TIMEOUT) { compose.onAllNodes(hasText(posts.first().content?.text.orEmpty()))
            .fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(BAR).assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp(startY = height * SWIPE_FROM, endY = top) }
        compose.onNodeWithTag(BAR).assertIsNotDisplayed()
        screenshots.record("feed-bar-hidden")
        compose.onRoot().performTouchInput { swipeDown(startY = centerY, endY = centerY + SHORT_SWIPE) }

        compose.onNodeWithTag(BAR).assertIsDisplayed()
    }

    @Composable
    private fun TabBar() {
        val tabs = listOf(NavigationDestination(0, "Bibliothèque", Icons.Outlined.CollectionsBookmark),
            NavigationDestination(1, "Fil", Icons.AutoMirrored.Outlined.Article))

        NavigationBar(NavigationItems(tabs, 1) {})
    }

    private fun model(community: Boolean, shown: List<SocialPostResponse> = posts,
        publications: SocialPublicationApi = unusedApi()): FeedViewModel {
        val feed = object : SocialFeedApi by unusedApi<SocialFeedApi>() {
            override suspend fun feed(scope: SocialFeedApi.ScopeFeed?, cursor: String?, limit: Int?) =
                CursorPageResponseSocialPostResponse(if (community) emptyList() else shown, null)

            override suspend fun post(id: Long, preview: Boolean?) = shown.first { it.id == id }.copy(deleted = true)
        }

        val scope = CoroutineScope(Dispatchers.Main)
        val changes = SocialPublicationRepository(feed, unusedApi(), publications, unusedApi(), unusedApi())
        val outbox = PostOutboxRepository(scope, PostDraftStore(folder.root.resolve(community.toString()), { null },
            "outbox"), OutboxServers(ComposerRepository(unusedApi(), unusedApi()), changes))
        val members = MemberApiFixture()

        return FeedViewModel(SocialFeedRepository(feed, community), changes, members.relationships,
            members.members, outbox)
    }

    private companion object {
        const val BAR = "bottom bar"
        const val LOAD_TIMEOUT = 5_000L
        const val SHORT_SWIPE = 300f
        const val SWIPE_FROM = 0.7f
    }
}
