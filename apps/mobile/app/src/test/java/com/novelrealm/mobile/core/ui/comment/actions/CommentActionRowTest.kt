package com.novelrealm.mobile.core.ui.comment.actions

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.comment.reaction.ReactionSlot
import com.novelrealm.mobile.core.ui.comment.reaction.reactionTarget
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class CommentActionRowTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val reply = ThreadComment(1, 2, "Jo", null, "Hello")

    @Test
    fun votingShowsWhichThumbIsActiveToScreenReaders() {
        val shown = mutableStateOf(reply)

        compose.setContent {
            NovelRealmTheme {
                CommentActionRow(CommentActionRowSpec(shown.value, colors.ink,
                    { shown.value = reply.copy(myVote = it) }, onReply = {}))
            }
        }

        val like = compose.onNodeWithContentDescription(context.getString(R.string.ui_vote_like_description))
        val dislike = compose.onNodeWithContentDescription(context.getString(R.string.ui_vote_dislike_description))

        like.assertIsOff().performClick()
        like.assertIsOn()
        dislike.assertIsOff().performClick()
        dislike.assertIsOn()
        like.assertIsOff()
    }

    @Test
    fun largeVoteCountsLeaveRoomToReplyAndReactOnANarrowThread() {
        val comment = reply.copy(likeCount = 1_200_000, dislikeCount = 1_200_000)
        val reactions = ReactionSlot(false, {}, ReactionPalette(), comment.reactionTarget {}, {})

        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NovelRealmTheme {
                    CommentActionRow(CommentActionRowSpec(comment, colors.ink, {}, {}, reactions),
                        Modifier.width(220.dp))
                }
            }
        }

        for (action in listOf(R.string.ui_comment_react_label, R.string.ui_comment_reply_label)) {
            compose.onNodeWithContentDescription(context.getString(action)).assertWidthIsAtLeast(NrSize.touch)
        }
    }
}
