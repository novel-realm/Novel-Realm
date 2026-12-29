package com.novelrealm.mobile.feature.socialfeed.post

import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTouchInput
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.feature.socialfeed.interaction.PostUiState
import com.novelrealm.mobile.feature.socialfeed.likes.PressedHeart
import com.novelrealm.mobile.feature.socialfeed.menu.rememberPostLinks
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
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
class PostScreenLikesTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun holdingAHeartAsksWhoLikedThePostOrTheReplyItBelongsTo() {
        val post = socialPost(7, text = "The ending").copy(spoiler = true, reactionCount = 4)
        val reply = ThreadComment(15, 2, "Mira", null, "The twist", likeCount = 3)
        val replies = DiscussionUiState(kind = Target.REPLY, threads = listOf(reply), isLoading = false,
            endReached = true)

        val page = PostUiState(post = post, revealed = true, discussion = replies)
        val navigation = PostNavigation(FeedNavigation({}, {}, {}, {}, {}, { _, _ -> }), {})
        val pressed = mutableListOf<PressedHeart>()

        screen.show {
            val links = rememberPostLinks(navigation.feed, null) {}
            val events = navigation.discussionEvents(page.revealed, pressed::add) {}

            PostContent(page, PostHooks(navigation, links, PostPageState(focus = false), events, pressed::add), {})
        }

        val heart = screen.compose.activity.getString(R.string.ui_post_like_description)
        val hearts = screen.compose.onAllNodesWithContentDescription(heart)
        hearts[0].performTouchInput { longClick() }
        hearts[1].performTouchInput { longClick() }

        val asked = listOf(PressedHeart(LikesTarget.Post(7), count = 4, revealed = true),
            PressedHeart(LikesTarget.Reply(15), count = 3, revealed = true))

        assertEquals(asked, pressed)
    }
}
