package com.novelrealm.mobile.core.ui.comment.list

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionEvents
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.afterComposer
import com.novelrealm.mobile.core.ui.comment.discussion.highlighting
import com.novelrealm.mobile.core.ui.comment.discussion.seen
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.ThreadReaction
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerUiState
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class DiscussionPanelTest {
    @get:Rule val screen = ScreenshotRule()
    private val compose get() = screen.compose
    private val layout = DiscussionLayout.Viewport(560.dp) { NrText(NrTextRole.Section, "Post") }

    @Test
    fun aSingleOrderNeedsNoMenuAndASecondOrderCanBeChosenUnderTheHeader() {
        val newest = compose.activity.getString(R.string.download_queue_newest_label)
        val oldest = compose.activity.getString(R.string.download_queue_oldest_label)
        val state = mutableStateOf(DiscussionUiState(isLoading = false, endReached = true))
        val events = DiscussionEvents(ReactionPalette()) { action ->
            if (action is DiscussionAction.Order) state.value = state.value.copy(order = action.order)
        }

        screen.show { DiscussionPanel(state.value, layout, events) }
        compose.onNodeWithText("Post").assertIsDisplayed()
        compose.onNodeWithContentDescription(newest).assertDoesNotExist()
        state.value = state.value.copy(orders = CommentOrder.entries)
        compose.onNodeWithContentDescription(newest).performClick()
        compose.onNodeWithText(oldest).performClick()
        compose.onNodeWithContentDescription(oldest).assertIsDisplayed()
        compose.onNodeWithContentDescription(newest).assertDoesNotExist()
    }

    @Test
    fun aPostReplyWithEarlierReactionsOffersOnlyReplyAndHeart() {
        val root = ThreadComment(8, 5, "Nox", null, "An answer", likeCount = 7, dislikeCount = 3, myVote = -1,
            reactions = listOf(ThreadReaction("OK", 5, false)))
        val state = DiscussionUiState(kind = Target.REPLY, threads = listOf(root), isLoading = false, endReached = true)
        val actions = mutableListOf<DiscussionAction>()
        val shown = mutableListOf<Pair<Long, Long>>()
        val events = DiscussionEvents(ReactionPalette(), onShowLikes = { id, count -> shown += id to count }) {
            actions += it
        }

        screen.show { DiscussionPanel(state, layout, events) }

        val heart = compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_post_like_description))
        heart.assertIsOff().performTouchInput { longClick() }
        assertEquals(listOf(8L to 7L), shown)
        compose.onNodeWithText("7").assertIsDisplayed()
        compose.onNodeWithText("OK", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_comment_reply_label))
            .assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_comment_react_label))
            .assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_vote_dislike_description))
            .assertDoesNotExist()

        val row = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNode()
        val reply = compose.activity.getString(R.string.ui_comment_reply_label)
        val like = compose.activity.getString(R.string.ui_post_like_description)
        val offered = row.config[SemanticsActions.CustomActions]

        assertEquals(listOf(reply, like), offered.map { it.label })
        compose.runOnIdle { offered.last().action() }

        val votes = actions.filterIsInstance<DiscussionAction.Vote>()

        assertEquals(listOf(DiscussionAction.Vote(8, 1, active = true)), votes)
    }

    @Test
    fun aMentionInsideAnAnswerStillOpensTheMember() {
        val root = ThreadComment(8, 5, "Nox", null, "@Kaito", mentions = listOf(MentionResponse("Kaito", "Kaito", 2)))
        val state = DiscussionUiState(kind = Target.REPLY, threads = listOf(root), isLoading = false, endReached = true)
        val actions = mutableListOf<DiscussionAction>()

        screen.show { DiscussionPanel(state, layout, DiscussionEvents(ReactionPalette()) { actions += it }) }

        compose.onNodeWithText(root.body).performTouchInput { click() }
        assertEquals(listOf(DiscussionAction.OpenUser(2)), actions.filterIsInstance<DiscussionAction.OpenUser>())
        assertTrue(actions.none { it is DiscussionAction.Vote })
    }

    @Test
    fun doubleTappingANestedReplyOnlyAddsAHeartToThatReply() {
        val child = ThreadComment(2, 5, "Nox", null, "An answer", myVote = -1)
        val root = ThreadComment(1, 4, "Jo", null, "A question", replies = listOf(child))
        val shown = mutableStateOf(root)
        val votes = mutableListOf<DiscussionAction.Vote>()
        val events = DiscussionEvents(ReactionPalette()) { action ->
            if (action is DiscussionAction.Vote) {
                votes += action
                shown.value = root.copy(replies = listOf(child.copy(myVote = 1, likeCount = 1)))
            }
        }

        screen.show {
            val state = DiscussionUiState(kind = Target.REPLY, threads = listOf(shown.value), isLoading = false,
                endReached = true, replyCounts = mapOf(1L to 1))

            DiscussionPanel(state, layout, events)
        }

        val words = compose.onNodeWithText(child.body)
        words.assertLeftPositionInRootIsEqualTo(108.dp)
        repeat(2) { words.performTouchInput { doubleClick() } }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_post_unlike_description))
            .assertIsDisplayed()
        assertEquals(listOf(DiscussionAction.Vote(2, 1, active = true)), votes)
    }

    @Test
    fun resettingTheDiscussionFoldsRepliesEvenWhenTheSameThreadIsStillOnScreen() {
        val reply = ThreadComment(2, 5, "Nox", null, "An answer")
        val root = ThreadComment(1, 4, "Jo", null, "A question", replies = listOf(reply))
        val fresh = DiscussionUiState(isLoading = false, threads = listOf(root), endReached = true)
        val state = mutableStateOf(fresh)
        val events = DiscussionEvents(ReactionPalette()) { action ->
            if (action is DiscussionAction.ShowReplies) state.value = state.value.seen(action)
        }

        screen.show { DiscussionPanel(state.value, layout, events) }

        val expand = compose.activity.resources.getQuantityString(R.plurals.ui_thread_show_count, 1, 1)
        compose.onNodeWithText(expand).performClick()
        compose.onNodeWithText(reply.body).assertIsDisplayed()

        state.value = fresh.copy(order = CommentOrder.Oldest)
        compose.onNodeWithText(reply.body).assertDoesNotExist()
        compose.onNodeWithText(expand).assertIsDisplayed()
    }

    @Test
    fun aReplyPointedAtShowsInItsThreadAndStaysOnceItsFlashIsOver() {
        val reply = ThreadComment(2, 5, "Nox", null, "An answer")
        val root = ThreadComment(1, 4, "Jo", null, "A question", replies = listOf(reply))
        val state = mutableStateOf(DiscussionUiState(isLoading = false, threads = listOf(root), endReached = true))

        screen.show { DiscussionPanel(state.value, layout, DiscussionEvents(ReactionPalette()) {}) }
        compose.onNodeWithText(reply.body).assertDoesNotExist()

        state.value = state.value.highlighting(reply.id)
        compose.onNodeWithText(reply.body).assertIsDisplayed()

        state.value = state.value.seen(DiscussionAction.HighlightShown)
        compose.onNodeWithText(reply.body).assertIsDisplayed()
    }

    @Test
    fun anEmptyDiscussionSaysSoInTheMiddleOfWhatTheArticleLeaves() {
        val article = 200.dp
        val page = DiscussionLayout.Viewport(560.dp) {
            NrText(NrTextRole.Section, "The article", Modifier.height(article))
        }

        val empty = DiscussionUiState(isLoading = false, endReached = true)

        screen.show { DiscussionPanel(empty, page, DiscussionEvents(ReactionPalette()) {}, Modifier.height(560.dp)) }

        val words = compose.onNodeWithText(compose.activity.getString(R.string.reader_comment_empty))
            .getUnclippedBoundsInRoot()

        assertTrue("${words.top} is too low", words.bottom < 480.dp)
        assertTrue("${words.top} is too high", words.top > article + 100.dp)
    }

    @Test
    fun findingACommentBelowALongPostKeepsTheReplyPromptInReach() {
        val comment = ThreadComment(10, 5, "Nox", null, "A comment")
        val state = DiscussionUiState(isLoading = false, threads = listOf(comment), endReached = true,
            highlightedCommentId = comment.id)
        val page = DiscussionLayout.Viewport(560.dp) {
            NrText(NrTextRole.Section, "A long post", Modifier.height(1_400.dp))
        }

        screen.show { DiscussionPanel(state, page, DiscussionEvents(ReactionPalette()) {}) }

        compose.onNodeWithText(comment.body).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.ui_composer_add_hint)).assertIsDisplayed()
    }

    @Test
    fun aHighlightInAShortDiscussionBringsTheHeadingUnderTheBar() {
        val list = LazyListState()
        val root = ThreadComment(42, 5, "Nox", null, "The table")
        val state = DiscussionUiState(isLoading = false, threads = listOf(root), endReached = true)
        val page = DiscussionLayout.Viewport(560.dp, list = list, topInset = 56.dp) {
            NrText(NrTextRole.Section, "The book", Modifier.height(240.dp))
        }

        val shown = mutableStateOf(state)

        val events = DiscussionEvents(ReactionPalette()) {}

        screen.show { DiscussionPanel(shown.value, page, events, Modifier.height(560.dp)) }
        compose.onNodeWithText(root.body).assertIsDisplayed()
        shown.value = state.copy(highlightedCommentId = root.id)
        compose.waitForIdle()

        val heading = list.layoutInfo.visibleItemsInfo.first { it.index == 1 }

        assertEquals(with(compose.density) { page.topInset.roundToPx() }, heading.offset)
        compose.onNodeWithText(root.body).assertIsDisplayed()
    }

    @Test
    fun pickingAGifInThePanelReturnsToTheDraftWithTheAttachment() {
        val gif = gif("wave", "https://gifs.example.org/wave.gif")
        val state = mutableStateOf(DiscussionUiState(
            gifAvailable = true, composerOpen = true, draft = "Hello",
            picker = GifPickerUiState(results = listOf(gif)),
        ))

        val events = DiscussionEvents(ReactionPalette()) { action ->
            if (action is DiscussionAction.Composer) state.value = state.value.afterComposer(action)
        }

        screen.show { DiscussionPanel(state.value, layout, events) }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_composer_attach_gif_description))
            .performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.reader_gif_description, 1))
            .performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.ui_composer_remove_gif_description))
            .assertIsDisplayed()
        compose.onNodeWithText("Hello").assertIsDisplayed()
    }
}
