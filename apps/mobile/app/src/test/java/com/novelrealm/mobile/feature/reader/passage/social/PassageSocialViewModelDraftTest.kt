package com.novelrealm.mobile.feature.reader.passage.social

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.client.model.ConversationRole
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.message
import com.novelrealm.mobile.core.ui.comment.discussion.replyIn
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.composer.insertAtSelection
import com.novelrealm.mobile.core.ui.mentionpicker.MENTION_SEARCH_DEBOUNCE_MILLIS
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val BLOCK = 3
private const val SEARCH_PAUSE_MILLIS = MENTION_SEARCH_DEBOUNCE_MILLIS

private val Alice = mentionSuggestion(id = 10, pseudo = "Alice", role = ConversationRole.PASSAGE_COMMENTER)

@OptIn(ExperimentalCoroutinesApi::class)
class PassageSocialViewModelDraftTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var me: UserResponse? = null
    private var thread = listOf(comment(1, replies = listOf(
        commentBy(2, userId = 11, pseudo = "Bob"), commentBy(3, userId = 13, pseudo = "Carole"),
    )))

    private var searchResults: List<MentionSuggestionResponse> = emptyList()
    private val searches = mutableListOf<String>()
    private val posted = mutableListOf<CreatePassageCommentRequest>()

    private val profileApi = FakeProfileApi().apply { onMe = { me ?: throw IOException() } }
    private val mentionApis = FakeMentionApis().apply {
        onSuggest = { (_, query) ->
            searches += query.orEmpty()
            searchResults
        }
    }

    private val passageCommentApi = FakePassageCommentApi().apply {
        onThread = { thread }
        onComment = { body ->
            posted += body
            passageComment(id = posted.size.toLong(), body = body.body.orEmpty())
        }
    }

    private fun viewModel(): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(profileApi, mentionApis = mentionApis),
            GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(false) } }),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return PassageSocialViewModel(CHAPTER_ID, PassageRepository(FakePassageActivityApi(), passageCommentApi),
            updates, composer, AnchorRepository(FakeAnnotationAnchorApi()))
    }

    /** The ViewModel with the thread of [BLOCK] open, where a draft can be sent. */
    private fun threadOpen(): PassageSocialViewModel =
        viewModel().apply { onAction(PassageSocialAction.OpenThread(BLOCK)) }

    @Test
    fun aFailedPostRestoresOnlyItsOwnPassageAfterTheReaderHasMoved() = runTest {
        val finish = CompletableDeferred<Unit>()
        passageCommentApi.onComment = { finish.await(); throw IOException() }

        val model = threadOpen()
        model.dispatch(DiscussionAction.ChangeDraft("Dans le premier passage"))
        model.dispatch(DiscussionAction.ToggleSpoiler)
        model.dispatch(DiscussionAction.Send)
        assertEquals(true, model.uiState.value.discussion.isSending)

        model.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        model.dispatch(DiscussionAction.ChangeDraft("Autre discussion"))
        finish.complete(Unit)
        runCurrent()

        assertEquals("Autre discussion", model.uiState.value.discussion.draft)
        model.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("Dans le premier passage", model.uiState.value.discussion.draft)
        assertEquals(true, model.uiState.value.discussion.spoiler)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message),
            model.uiState.value.discussion.sendError)
    }

    @Test
    fun theReaderIsShownAtTheHeadOfTheComposer() = runTest {
        me = user(id = 1, pseudo = "Zoé", email = "zoe@example.org").copy(avatarUrl = "/avatars/zoe.png")

        val state = viewModel().uiState.value

        assertEquals("/avatars/zoe.png", state.discussion.myAvatarUrl)
        assertEquals("Zoé", state.discussion.myPseudo)
    }

    @Test
    fun withoutAProfileTheComposerKeepsTheInitial() = runTest {
        assertNull(viewModel().uiState.value.discussion.myPseudo)
    }

    @Test
    fun theMentionButtonTypesAnAtAfterASpaceWhenNeeded() = runTest {
        val viewModel = viewModel()

        val typedAfter = listOf("" to "@", "Salut" to "Salut @", "Salut " to "Salut @", "Salut\n" to "Salut\n@")

        typedAfter.forEach { (draft, typed) ->
            val edit = TextFieldValue(draft, TextRange(draft.length)).insertAtSelection("@")
            viewModel.dispatch(DiscussionAction.ChangeDraft(edit.text, edit.selection.end))

            assertEquals(typed, viewModel.uiState.value.discussion.draft)
        }

        assertEquals(emptyList<String>(), searches)
    }

    @Test
    fun aLoneAtAsksAtOnceThePeopleOfThePassageOpen() = runTest {
        val bob = mentionSuggestion(id = 11, pseudo = "Bob", role = ConversationRole.REPLIED_AUTHOR)
        searchResults = listOf(bob, Alice)

        val viewModel = threadOpen()

        viewModel.replyTo(commentBy(2, userId = 11, pseudo = "Bob"))
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Bob merci @"))

        assertEquals(listOf(bob, Alice), viewModel.uiState.value.discussion.mentions.suggestions)
        assertEquals(listOf(""), searches)
        assertEquals(MentionPlace.Passage(CHAPTER_ID, BLOCK, replyTo = 2), mentionApis.queries.single().place)
    }

    @Test
    fun aTypedMentionIsSearchedOnceTheReaderPauses() = runTest {
        searchResults = listOf(Alice)

        val viewModel = threadOpen()

        viewModel.dispatch(DiscussionAction.ChangeDraft("@A"))
        advanceTimeBy(SEARCH_PAUSE_MILLIS / 2)
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Al"))
        advanceTimeBy(SEARCH_PAUSE_MILLIS - 1)
        runCurrent()
        assertEquals(emptyList<String>(), searches)

        advanceTimeBy(SEARCH_PAUSE_MILLIS * 2)
        runCurrent()
        assertEquals(listOf("Al"), searches)
        assertEquals(listOf(Alice), viewModel.uiState.value.discussion.mentions.suggestions)
    }

    @Test
    fun leavingTheMentionClearsTheSuggestions() = runTest {
        thread = listOf(commentBy(1, Alice.id, Alice.pseudo))

        val viewModel = threadOpen()
        viewModel.dispatch(DiscussionAction.ChangeDraft("Merci @"))

        viewModel.dispatch(DiscussionAction.ChangeDraft("Merci"))

        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.discussion.mentions)
    }

    @Test
    fun aPickedMentionReplacesTheQueryAndIsSentWhileItStaysInTheText() = runTest {
        val viewModel = threadOpen()
        viewModel.dispatch(DiscussionAction.ChangeDraft("Merci @Al"))

        viewModel.dispatch(DiscussionAction.PickMention(Alice))

        assertEquals("Merci @Alice ", viewModel.uiState.value.discussion.draft)
        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.discussion.mentions)
        viewModel.dispatch(DiscussionAction.Send)
        assertEquals(listOf(Alice.id), posted.single().mentionedUserIds)
    }

    @Test
    fun answeringSomeoneElseOnAnEmptyDraftMentionsThem() = runTest {
        val viewModel = threadOpen()
        val target = commentBy(2, userId = 11, pseudo = "Bob")

        viewModel.replyTo(target)

        assertEquals("@Bob ", viewModel.uiState.value.discussion.draft)

        val state = viewModel.uiState.value.discussion
        assertEquals(target.id, state.reply?.toCommentId)
        assertEquals(target.toThreadComment(), state.threads.message(target.id))
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Bob d'accord"))
        viewModel.dispatch(DiscussionAction.Send)
        assertEquals(listOf(11L), posted.single().mentionedUserIds)
    }

    @Test
    fun answeringSomeonePutsTheCommentStartedAsideAndTheCrossBringsItBack() = runTest {
        val viewModel = threadOpen()
        viewModel.dispatch(DiscussionAction.ChangeDraft("Déjà commencé"))
        viewModel.dispatch(DiscussionAction.ToggleSpoiler)

        viewModel.replyTo(commentBy(3, userId = 12, pseudo = "Moi", mine = true))
        assertEquals("" to false, viewModel.uiState.value.discussion.run { draft to spoiler })
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Bob @Moi"))

        viewModel.dispatch(DiscussionAction.CancelComposer)
        assertEquals("Déjà commencé" to true, viewModel.uiState.value.discussion.run { draft to spoiler })
        assertFalse(viewModel.uiState.value.discussion.composerOpen)
        viewModel.dispatch(DiscussionAction.Send)
        assertNull(posted.single().parentId)
        assertEquals("Déjà commencé", posted.single().body)
    }

    @Test
    fun aTextWrittenToSomeoneNeverPassesToAnotherPerson() = runTest {
        val viewModel = threadOpen()
        val bob = commentBy(2, userId = 11, pseudo = "Bob")
        val carole = commentBy(3, userId = 13, pseudo = "Carole")

        viewModel.replyTo(bob)
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Bob je ne suis pas d'accord", 4))
        viewModel.replyTo(carole)
        assertEquals("@Carole ", viewModel.uiState.value.discussion.draft)

        viewModel.replyTo(bob)
        assertEquals("@Bob je ne suis pas d'accord" to 4, viewModel.uiState.value.discussion.run { draft to caret })
        viewModel.dispatch(DiscussionAction.Send)
        assertEquals(2L to listOf(11L), posted.single().run { parentId to mentionedUserIds })

        viewModel.replyTo(bob)
        assertEquals("@Bob ", viewModel.uiState.value.discussion.draft)
    }

    @Test
    fun aReplyLeftWithBackKeepsThePersonAndAnUntouchedOneLeavesTheField() = runTest {
        val viewModel = threadOpen()
        viewModel.replyTo(commentBy(2, userId = 11, pseudo = "Bob"))
        viewModel.dispatch(DiscussionAction.CloseComposer)
        assertEquals("" to null, viewModel.uiState.value.discussion.run { draft to reply })

        viewModel.replyTo(commentBy(2, userId = 11, pseudo = "Bob"))
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Bob d'accord"))
        viewModel.dispatch(DiscussionAction.CloseComposer)
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        assertEquals("" to null, viewModel.uiState.value.discussion.run { draft to reply })

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("@Bob d'accord" to 2L, viewModel.uiState.value.discussion.run { draft to reply?.toCommentId })
    }

    @Test
    fun answeringTheFirstMessageOfTheThreadMentionsNobody() = runTest {
        val root = commentBy(1, userId = 11, pseudo = "Bob")
        thread = listOf(root)

        val viewModel = threadOpen()
        viewModel.replyTo(root)

        assertEquals("", viewModel.uiState.value.discussion.draft)

        val state = viewModel.uiState.value.discussion
        assertEquals(root.id, state.reply?.toCommentId)
        assertEquals(root.toThreadComment(), state.threads.message(root.id))
    }

    @Test
    fun closingTheThreadDropsThePendingSearchButKeepsTheMentionsOfTheDraftOfItsPassage() = runTest {
        val viewModel = threadOpen()
        viewModel.dispatch(DiscussionAction.PickMention(Alice))
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Alice @Bo"))

        viewModel.onAction(PassageSocialAction.CloseThread)
        advanceTimeBy(SEARCH_PAUSE_MILLIS * 2)
        runCurrent()

        assertEquals(emptyList<String>(), searches)
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("@Alice @Bo", viewModel.uiState.value.discussion.draft)
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Alice"))
        viewModel.dispatch(DiscussionAction.Send)
        assertEquals(listOf(Alice.id), posted.single().mentionedUserIds)
    }

    @Test
    fun openingAnotherPassageForgetsTheMentionsOfTheKeptDraft() = runTest {
        val viewModel = threadOpen()
        viewModel.dispatch(DiscussionAction.PickMention(Alice))
        viewModel.onAction(PassageSocialAction.CloseThread)

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        assertEquals("", viewModel.uiState.value.discussion.draft)
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Alice"))
        viewModel.dispatch(DiscussionAction.Send)

        assertEquals(emptyList<Long>(), posted.single().mentionedUserIds)
    }
}

internal fun PassageSocialViewModel.replyTo(comment: PassageCommentResponse) {
    val root = uiState.value.discussion.threads.first { row ->
        row.id == comment.id || row.replies.any { it.id == comment.id }
    }

    dispatch(comment.toThreadComment().replyIn(root.id))
}

internal fun PassageSocialViewModel.dispatch(action: DiscussionAction) = onAction(PassageSocialAction.Comment(action))
