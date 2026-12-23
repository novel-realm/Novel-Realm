package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.client.model.CommentCountResponse
import com.novelrealm.client.model.ConversationRole
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.account.MentionQuery
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.FakeGifFavoriteApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L

private val Reply = chapterComment(id = 21, body = "Réponse").copy(userId = 30, pseudo = "Carole")
private val MyRoot = chapterComment(id = 1, body = "Le mien").copy(userId = 10, pseudo = "Moi", mine = true)
private val AnsweredRoot =
    chapterComment(id = 2, body = "Racine").copy(userId = 20, pseudo = "Bob", replies = listOf(Reply))
private val Gif = gif(id = "g", url = "https://gif/anim.gif").copy(previewUrl = "https://gif/still.png")

class ChapterCommentsViewModelComposerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, page -> chapterCommentPage(listOf(MyRoot, AnsweredRoot), page = page, totalPages = 1) }
        onCount = { CommentCountResponse(3) }
        onCreate = { throw IOException("offline") }
    }

    private val profileApi = FakeProfileApi()
    private val mentionApis = FakeMentionApis().apply {
        onSuggest = {
            listOf(
                mentionSuggestion(20, "Bob", ConversationRole.CHAPTER_COMMENTER),
                mentionSuggestion(30, "Carole", ConversationRole.CHAPTER_COMMENTER),
            )
        }
    }

    private val gifApi = FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(true) } }
    private val favoriteApi = FakeGifFavoriteApi()

    /** Built on first use, once the rule has set the main dispatcher the ViewModel loads on. */
    private val viewModel by lazy {
        val composer = DiscussionComposerStore(
            userRepository(profileApi = profileApi, mentionApis = mentionApis),
            GifRepository(gifApi),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(favoriteApi),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        ChapterCommentsViewModel(CHAPTER_ID, CommentRepository(commentApi, FakeChapterCommentFeedbackApi()),
            updates, composer)
    }

    @Test
    fun replyingToAReplyOpensTheDraftOnAMentionOfItsAuthor() = runTest {
        viewModel.onAction(
            ChapterCommentsAction.StartReply(rootId = 2, toUserId = 30, toPseudo = "Carole", mention = true),
        )

        val opened = viewModel.uiState.value
        assertTrue(opened.composerOpen)
        assertEquals("@Carole ", opened.draft)
        assertEquals(ComposerTarget.Reply(rootId = 2, toPseudo = "Carole"), opened.target)
    }

    @Test
    fun replyingToTheRootOpensAnEmptyDraft() = runTest {
        viewModel.onAction(
            ChapterCommentsAction.StartReply(rootId = 2, toUserId = 20, toPseudo = "Bob", mention = false),
        )

        assertEquals("", viewModel.uiState.value.draft)
    }

    @Test
    fun editingOpensTheDraftOnTheMessage() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartEdit(Reply, rootId = 2))

        val opened = viewModel.uiState.value
        assertEquals("Réponse", opened.draft)
        assertEquals(ComposerTarget.Edit(Reply, rootId = 2), opened.target)
    }

    @Test
    fun aBareAtOffersThePeopleOfTheChapterAndPickingOneCompletesTheDraft() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Salut @"))

        val suggestions = viewModel.uiState.value.mentions.suggestions
        assertEquals(listOf(20L, 30L), suggestions.map { it.id })
        assertEquals(listOf(MentionQuery(MentionPlace.Chapter(CHAPTER_ID), "")), mentionApis.queries)

        viewModel.onAction(ChapterCommentsAction.PickMention(suggestions.first()))

        val picked = viewModel.uiState.value
        assertEquals("Salut @Bob ", picked.draft)
        assertEquals(MentionSuggestionsUiState.Closed, picked.mentions)
    }

    @Test
    fun aReplyAsksTheMentionsOfTheMessageItAnswers() = runTest {
        viewModel.onAction(
            ChapterCommentsAction.StartReply(rootId = 2, toUserId = 30, toPseudo = "Carole", mention = false, 21),
        )

        viewModel.onAction(ChapterCommentsAction.ChangeDraft("@"))

        assertEquals(MentionPlace.Chapter(CHAPTER_ID, replyTo = 21), mentionApis.queries.single().place)
    }

    @Test
    fun dismissingTheMentionsClosesThemAndKeepsTheDraft() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Salut @"))
        viewModel.onAction(ChapterCommentsAction.DismissMentions)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Salut @B"))

        assertEquals("Salut @B", viewModel.uiState.value.draft)
        assertFalse(viewModel.uiState.value.mentions.isOpen)
    }

    @Test
    fun typingClearsThePreviousSendError() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Bravo"))
        viewModel.onAction(ChapterCommentsAction.Send)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), viewModel.uiState.value.sendError)

        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Bravo !"))

        assertNull(viewModel.uiState.value.sendError)
    }

    @Test
    fun attachingAGifClosesThePickerAndClosingTheComposerKeepsTheGifForTheNextOpening() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.OpenGifPicker)
        assertTrue(viewModel.uiState.value.gifPickerOpen)

        viewModel.onAction(ChapterCommentsAction.AttachGif(Gif))

        val attached = viewModel.uiState.value
        assertFalse(attached.gifPickerOpen)
        assertEquals(Gif, attached.attachedGif)

        viewModel.onAction(ChapterCommentsAction.CloseComposer)

        val closed = viewModel.uiState.value
        assertEquals(Gif, closed.attachedGif)
        assertFalse(closed.composerOpen)

        viewModel.onAction(ChapterCommentsAction.StartNewThread)

        val reopened = viewModel.uiState.value
        assertTrue(reopened.composerOpen)
        assertEquals(Gif, reopened.attachedGif)
    }

    @Test
    fun editingStartsOnTheMessageAndClosingTheEditBringsBackTheCommentKept() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Brouillon"))
        viewModel.onAction(ChapterCommentsAction.CloseComposer)

        viewModel.onAction(ChapterCommentsAction.StartEdit(Reply, rootId = 2))
        assertEquals("Réponse", viewModel.uiState.value.draft)

        viewModel.onAction(ChapterCommentsAction.CloseComposer)

        val closed = viewModel.uiState.value
        assertEquals("Brouillon", closed.draft)
        assertEquals(ComposerTarget.NewThread, closed.target)
        assertFalse(closed.composerOpen)
    }

    @Test
    fun switchingBetweenAReplyAndTheChapterRestoresEachDraftAndCaret() = runTest {
        val reply = ChapterCommentsAction.StartReply(2, 10, "Alice", false)
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Chapitre", 2))
        viewModel.onAction(ChapterCommentsAction.AttachGif(Gif))
        viewModel.onAction(reply)
        viewModel.onAction(ChapterCommentsAction.ChangeDraft("Réponse", 3))
        viewModel.onAction(ChapterCommentsAction.StartNewThread)

        assertEquals("Chapitre", viewModel.uiState.value.draft)
        assertEquals(2, viewModel.uiState.value.caret)
        assertEquals(Gif, viewModel.uiState.value.attachedGif)
        viewModel.onAction(reply)
        assertEquals("Réponse", viewModel.uiState.value.draft)
        assertEquals(3, viewModel.uiState.value.caret)
        assertNull(viewModel.uiState.value.attachedGif)
    }

    @Test
    fun aRemovedGifLeavesTheDraftOpen() = runTest {
        viewModel.onAction(ChapterCommentsAction.StartNewThread)
        viewModel.onAction(ChapterCommentsAction.AttachGif(Gif))
        viewModel.onAction(ChapterCommentsAction.RemoveGif)

        val afterRemoval = viewModel.uiState.value
        assertNull(afterRemoval.attachedGif)
        assertTrue(afterRemoval.composerOpen)
    }

    @Test
    fun theComposerShowsTheReadersOwnAvatar() = runTest {
        profileApi.onMe = { user(id = 10, pseudo = "Moi").copy(avatarUrl = "/avatars/moi.png") }

        val state = viewModel.uiState.value
        assertEquals("Moi", state.myPseudo)
        assertEquals("/avatars/moi.png", state.myAvatarUrl)
    }

    @Test
    fun aGifCheckThatFailedIsAskedAgainWhenTheComposerOpens() = runTest {
        gifApi.onAvailability = { throw IOException("offline") }
        assertFalse(viewModel.uiState.value.gifAvailable)

        gifApi.onAvailability = { GifAvailabilityResponse(true) }
        viewModel.onAction(ChapterCommentsAction.StartNewThread)

        assertTrue(viewModel.uiState.value.gifAvailable)
    }

    @Test
    fun theHeartOfAGifInAMessageKeepsItAmongTheFavouritesAtOnce() = runTest {
        viewModel.onAction(ChapterCommentsAction.ToggleGifFavorite(Gif))

        assertTrue(Gif in viewModel.uiState.value.gifFavorites)
        assertTrue("add g" in favoriteApi.calls)

        viewModel.onAction(ChapterCommentsAction.ToggleGifFavorite(Gif))

        assertFalse(Gif in viewModel.uiState.value.gifFavorites)
        assertTrue("remove g" in favoriteApi.calls)
    }
}
