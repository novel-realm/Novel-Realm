package com.novelrealm.mobile.core.ui.comment.thread

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class CommentThreadSpoilerTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose

    private fun showThread(unfolded: Int = 0, root: () -> ThreadComment) {
        val counts = mutableStateOf(mapOf(1L to unfolded))
        val actions = CommentThreadActions(onReply = { _, _ -> }, onDelete = null, onOpenUser = {},
            onShowReplies = { id, count -> counts.value += id to count })

        screen.show { CommentThread(root(), actions.copy(replyCounts = counts.value)) }
    }

    @Test
    fun theReadersOwnMarkedCommentShowsWithItsRepliesFromTheMomentItLeaves() {
        val reply = passageComment(2, "An answer")
        val sent = passageComment(1, "My own theory", listOf(reply)).copy(spoiler = true, mine = true)
            .toThreadComment()
        val shown = mutableStateOf(sent.copy(sending = true, replies = emptyList()))

        showThread(unfolded = 1) { shown.value }
        compose.onNodeWithText(sent.body).assertIsDisplayed()

        shown.value = sent.highlighting(reply.id)
        compose.onNodeWithText(sent.body).assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
    }

    @Test
    fun aHighlightedReplyWaitsForItsMarkedRootToBeRevealed() {
        val reply = passageComment(2, "An answer").copy(spoiler = true, ownSpoiler = false)
        val root = passageComment(1, "A secret", listOf(reply)).copy(mine = false, spoiler = true)

        showThread(unfolded = 1) { root.toThreadComment().highlighting(reply.id) }

        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNodeWithText(root.body).assertDoesNotExist()

        compose.onNodeWithText(compose.activity.getString(R.string.kit_spoiler_reveal_label)).performClick()
        compose.onNodeWithText(root.body).assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
    }

    @Test
    fun theReplyToggleWaitsBehindTheRootAndAMarkedAnswerKeepsItsOwnVeil() {
        val reply = passageComment(2, "An answer").copy(spoiler = true)
        val root = passageComment(1, "A secret", listOf(reply)).copy(mine = false, spoiler = true)
        val show = compose.activity.getString(R.string.kit_spoiler_reveal_label)
        val replies = compose.activity.resources.getQuantityString(R.plurals.ui_thread_show_count, 1, 1)

        showThread { root.toThreadComment() }

        compose.onNodeWithText(replies).assertDoesNotExist()
        compose.onNodeWithText(show).performClick()
        compose.onNodeWithText(replies).performClick()
        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNodeWithText(show).performClick()
        compose.onNodeWithText(reply.body).assertIsDisplayed()
    }

    @Test
    fun openingRepliesUnderARemovedCommentKeepsOnlyMarkedRepliesCovered() {
        val reply = passageComment(2, "The ending")
        val marked = passageComment(3, "The sequel").copy(spoiler = true)
        val root = passageComment(1, "Removed", listOf(reply, marked)).copy(deleted = true, spoiler = true)
        val show = compose.activity.getString(R.string.kit_spoiler_reveal_label)
        val replies = compose.activity.resources.getQuantityString(R.plurals.ui_thread_show_count, 2, 2)

        showThread { root.toThreadComment() }

        compose.onNodeWithText(compose.activity.getString(R.string.ui_comment_deleted_message)).assertIsDisplayed()
        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNodeWithText(replies).performClick()

        compose.onNodeWithText(reply.body).assertIsDisplayed()
        compose.onNodeWithText(marked.body).assertDoesNotExist()
        compose.onNodeWithText(show).performClick()

        compose.onNodeWithText(marked.body).assertIsDisplayed()
        compose.onNodeWithText(root.body).assertDoesNotExist()
    }
}
