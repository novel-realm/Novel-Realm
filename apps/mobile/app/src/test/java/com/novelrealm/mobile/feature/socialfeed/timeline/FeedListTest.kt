package com.novelrealm.mobile.feature.socialfeed.timeline

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.hidingheader.rememberNrHidingHeaderState
import com.novelrealm.mobile.feature.socialfeed.likes.PressedHeart
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostLinks
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class FeedListTest {
    @get:Rule val screen = ScreenshotRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun changingOnlyTheLoadingFooterDoesNotScanTheWholeFeedAgain() {
        val posts = object : AbstractList<SocialPostResponse>() {
            override val size = 500
            var tailReads = 0

            override fun get(index: Int): SocialPostResponse {
                if (index == lastIndex) tailReads++

                return socialPost(index.toLong() + 1, text = "Post $index")
            }
        }

        val state = mutableStateOf(FeedUiState(posts = posts, loaded = true))
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })
        screen.show {
            val page = FeedPage(state.value, rememberLazyListState(), rememberNrHidingHeaderState(100f))
            FeedContent(page, rememberPostLinks(navigation, null) {}) {}
        }

        screen.compose.onNodeWithText("Post 0").assertIsDisplayed()

        val before = posts.tailReads
        state.value = state.value.copy(older = OlderPage.Loading)
        screen.compose.waitForIdle()
        assertEquals(before, posts.tailReads)

        state.value = state.value.copy(removed = setOf(1L))
        screen.compose.onNodeWithText("Post 0").assertDoesNotExist()
        screen.compose.onNodeWithText("Post 1").assertIsDisplayed()
    }

    @Test
    fun consecutiveGatesEachShowTheirOwnAuthorAndRevealAction() {
        val first = socialPost(2, text = "First ending").copy(spoilerHidden = true, mine = false)
        val second = first.copy(id = 1, author = first.author.copy(id = 9, pseudo = "Iris"))
        val model = FeedTestbed(Dispatchers.Main, folder.root).loaded(first, second)
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })
        val compose = screen.compose

        screen.show { FeedScreen(navigation, model = model) }

        compose.onNodeWithText(first.author.pseudo).assertIsDisplayed()
        compose.onNodeWithText("Iris").assertIsDisplayed()
        compose.onAllNodesWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).assertCountEquals(2)
        compose.onNodeWithText("First ending").assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.common_share)).assertDoesNotExist()
    }

    @Test
    fun aSuccessfulRetryShowsThePostEvenIfTheFirstFeedPageFailed() {
        val testbed = FeedTestbed(Dispatchers.Main, folder.root)
        val model = testbed.model { throw IOException("offline") }
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })
        val sent = socialPost(4, text = "Written offline").copy(mine = true)
        val compose = screen.compose
        val unreachable = compose.activity.getString(R.string.error_network_unreachable_message)

        screen.show { FeedScreen(navigation, model = model) }
        compose.onNodeWithText(unreachable).assertIsDisplayed()
        compose.runOnIdle { testbed.publications.announce(PostChange.Published(sent)) }

        compose.onNodeWithText("Written offline").assertIsDisplayed()
        compose.onNodeWithText(unreachable).assertDoesNotExist()
    }

    @Test
    fun aPostThatCouldNotLeaveShowsAboveAFeedThatDoesNotLoad() {
        val testbed = FeedTestbed(Dispatchers.Main, folder.root)
        val model = testbed.model { throw IOException("offline") }
        val compose = screen.compose
        val unreachable = compose.activity.getString(R.string.error_network_unreachable_message)

        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })

        screen.show { FeedScreen(navigation, model = model) }
        compose.runOnIdle { testbed.outbox.send(PostDraft(text = "Written offline")) }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.feed_abandon_post_description))
            .assertIsDisplayed()
        compose.onNodeWithText(unreachable).assertIsDisplayed()
    }

    @Test
    fun holdingTheHeartOfAPostAsksWhoLikedItUnlessNobodyDid() {
        val liked = socialPost(2, text = "The ending").copy(reactionCount = 3)
        val state = FeedUiState(posts = listOf(liked, socialPost(1, text = "Alone")), loaded = true)
        val navigation = FeedNavigation({}, {}, {}, {}, {}, { _, _ -> })
        val pressed = mutableListOf<PressedHeart>()
        val compose = screen.compose

        screen.show {
            val page = FeedPage(state, rememberLazyListState(), rememberNrHidingHeaderState(100f))

            FeedList(page, state.posts, FeedRowHooks(rememberPostLinks(navigation, null) {}, {}, pressed::add) {})
        }

        val hearts = compose.onAllNodesWithContentDescription(
            compose.activity.getString(R.string.ui_post_like_description))
        hearts[0].performTouchInput { longClick() }
        hearts[1].performTouchInput { longClick() }

        assertEquals(listOf(PressedHeart(LikesTarget.Post(2), count = 3, revealed = false)), pressed)
    }
}
