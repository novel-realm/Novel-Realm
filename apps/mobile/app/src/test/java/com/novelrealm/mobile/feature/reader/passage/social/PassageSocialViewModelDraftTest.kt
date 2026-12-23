package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.client.model.ConversationRole
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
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
    private var thread: List<PassageCommentResponse> = emptyList()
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
        model.onAction(PassageSocialAction.ChangeDraft("Dans le premier passage"))
        model.onAction(PassageSocialAction.ToggleSpoiler)
        model.onAction(PassageSocialAction.Send)
        assertEquals(true, model.uiState.value.isSending)

        model.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        model.onAction(PassageSocialAction.ChangeDraft("Autre discussion"))
        finish.complete(Unit)
        runCurrent()

        assertEquals("Autre discussion", model.uiState.value.draft)
        model.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("Dans le premier passage", model.uiState.value.draft)
        assertEquals(true, model.uiState.value.spoiler)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), model.uiState.value.error)
    }

    @Test
    fun theReaderIsShownAtTheHeadOfTheComposer() = runTest {
        me = user(id = 1, pseudo = "Zoé", email = "zoe@example.org").copy(avatarUrl = "/avatars/zoe.png")

        val state = viewModel().uiState.value

        assertEquals("/avatars/zoe.png", state.myAvatarUrl)
        assertEquals("Zoé", state.myPseudo)
    }

    @Test
    fun withoutAProfileTheComposerKeepsTheInitial() = runTest {
        assertNull(viewModel().uiState.value.myPseudo)
    }

    @Test
    fun theMentionButtonTypesAnAtAfterASpaceWhenNeeded() = runTest {
        val viewModel = viewModel()

        val typedAfter = listOf("" to "@", "Salut" to "Salut @", "Salut " to "Salut @", "Salut\n" to "Salut\n@")

        typedAfter.forEach { (draft, typed) ->
            viewModel.onAction(PassageSocialAction.ChangeDraft(draft))
            viewModel.onAction(PassageSocialAction.InsertMentionTrigger)

            assertEquals(typed, viewModel.uiState.value.draft)
        }

        assertEquals(emptyList<String>(), searches)
    }

    @Test
    fun aLoneAtAsksAtOnceThePeopleOfThePassageOpen() = runTest {
        val bob = mentionSuggestion(id = 11, pseudo = "Bob", role = ConversationRole.REPLIED_AUTHOR)
        searchResults = listOf(bob, Alice)

        val viewModel = threadOpen()

        viewModel.onAction(PassageSocialAction.StartReply(commentBy(2, userId = 11, pseudo = "Bob")))
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob merci @"))

        assertEquals(listOf(bob, Alice), viewModel.uiState.value.mentions.suggestions)
        assertEquals(listOf(""), searches)
        assertEquals(MentionPlace.Passage(CHAPTER_ID, BLOCK, replyTo = 2), mentionApis.queries.single().place)
    }

    @Test
    fun aTypedMentionIsSearchedOnceTheReaderPauses() = runTest {
        searchResults = listOf(Alice)

        val viewModel = threadOpen()

        viewModel.onAction(PassageSocialAction.ChangeDraft("@A"))
        advanceTimeBy(SEARCH_PAUSE_MILLIS / 2)
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Al"))
        advanceTimeBy(SEARCH_PAUSE_MILLIS - 1)
        runCurrent()
        assertEquals(emptyList<String>(), searches)

        advanceTimeBy(SEARCH_PAUSE_MILLIS * 2)
        runCurrent()
        assertEquals(listOf("Al"), searches)
        assertEquals(listOf(Alice), viewModel.uiState.value.mentions.suggestions)
    }

    @Test
    fun leavingTheMentionClearsTheSuggestions() = runTest {
        thread = listOf(commentBy(1, Alice.id, Alice.pseudo))

        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.ChangeDraft("Merci @"))

        viewModel.onAction(PassageSocialAction.ChangeDraft("Merci"))

        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.mentions)
    }

    @Test
    fun aPickedMentionReplacesTheQueryAndIsSentWhileItStaysInTheText() = runTest {
        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.ChangeDraft("Merci @Al"))

        viewModel.onAction(PassageSocialAction.PickMention(Alice))

        assertEquals("Merci @Alice ", viewModel.uiState.value.draft)
        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.mentions)
        viewModel.onAction(PassageSocialAction.Send)
        assertEquals(listOf(Alice.id), posted.single().mentionedUserIds)
    }

    @Test
    fun answeringSomeoneElseOnAnEmptyDraftMentionsThem() = runTest {
        val viewModel = threadOpen()
        val target = commentBy(2, userId = 11, pseudo = "Bob")

        viewModel.onAction(PassageSocialAction.StartReply(target))

        assertEquals("@Bob ", viewModel.uiState.value.draft)
        assertEquals(target, viewModel.uiState.value.replyTo)
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob d'accord"))
        viewModel.onAction(PassageSocialAction.Send)
        assertEquals(listOf(11L), posted.single().mentionedUserIds)
    }

    @Test
    fun answeringSomeonePutsTheCommentStartedAsideAndTheCrossBringsItBack() = runTest {
        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.ChangeDraft("Déjà commencé"))
        viewModel.onAction(PassageSocialAction.ToggleSpoiler)

        viewModel.onAction(PassageSocialAction.StartReply(commentBy(3, userId = 12, pseudo = "Moi", mine = true)))
        assertEquals("" to false, viewModel.uiState.value.run { draft to spoiler })
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob @Moi"))

        viewModel.onAction(PassageSocialAction.CancelReply)
        assertEquals("Déjà commencé" to true, viewModel.uiState.value.run { draft to spoiler })
        assertFalse(viewModel.uiState.value.editing)
        viewModel.onAction(PassageSocialAction.Send)
        assertNull(posted.single().parentId)
        assertEquals("Déjà commencé", posted.single().body)
    }

    @Test
    fun aTextWrittenToSomeoneNeverPassesToAnotherPerson() = runTest {
        val viewModel = threadOpen()
        val bob = PassageSocialAction.StartReply(commentBy(2, userId = 11, pseudo = "Bob"))
        val carole = PassageSocialAction.StartReply(commentBy(3, userId = 13, pseudo = "Carole"))

        viewModel.onAction(bob)
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob je ne suis pas d'accord", 4))
        viewModel.onAction(carole)
        assertEquals("@Carole ", viewModel.uiState.value.draft)

        viewModel.onAction(bob)
        assertEquals("@Bob je ne suis pas d'accord" to 4, viewModel.uiState.value.run { draft to caret })
        viewModel.onAction(PassageSocialAction.Send)
        assertEquals(2L to listOf(11L), posted.single().run { parentId to mentionedUserIds })

        viewModel.onAction(bob)
        assertEquals("@Bob ", viewModel.uiState.value.draft)
    }

    @Test
    fun aReplyLeftWithBackKeepsThePersonAndAnUntouchedOneLeavesTheField() = runTest {
        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.StartReply(commentBy(2, userId = 11, pseudo = "Bob")))
        viewModel.onAction(PassageSocialAction.SetEditing(false))
        assertEquals("" to null, viewModel.uiState.value.run { draft to replyTo })

        viewModel.onAction(PassageSocialAction.StartReply(commentBy(2, userId = 11, pseudo = "Bob")))
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob d'accord"))
        viewModel.onAction(PassageSocialAction.SetEditing(false))
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        assertEquals("" to null, viewModel.uiState.value.run { draft to replyTo })

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("@Bob d'accord" to 2L, viewModel.uiState.value.run { draft to replyTo?.id })
    }

    @Test
    fun answeringTheFirstMessageOfTheThreadMentionsNobody() = runTest {
        val root = commentBy(1, userId = 11, pseudo = "Bob")
        thread = listOf(root)

        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.StartReply(root))

        assertEquals("", viewModel.uiState.value.draft)
        assertEquals(root, viewModel.uiState.value.replyTo)
    }

    @Test
    fun closingTheThreadDropsThePendingSearchButKeepsTheMentionsOfTheDraftOfItsPassage() = runTest {
        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.PickMention(Alice))
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Alice @Bo"))

        viewModel.onAction(PassageSocialAction.CloseThread)
        advanceTimeBy(SEARCH_PAUSE_MILLIS * 2)
        runCurrent()

        assertEquals(emptyList<String>(), searches)
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        assertEquals("@Alice @Bo", viewModel.uiState.value.draft)
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Alice"))
        viewModel.onAction(PassageSocialAction.Send)
        assertEquals(listOf(Alice.id), posted.single().mentionedUserIds)
    }

    @Test
    fun openingAnotherPassageForgetsTheMentionsOfTheKeptDraft() = runTest {
        val viewModel = threadOpen()
        viewModel.onAction(PassageSocialAction.PickMention(Alice))
        viewModel.onAction(PassageSocialAction.CloseThread)

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        assertEquals("", viewModel.uiState.value.draft)
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Alice"))
        viewModel.onAction(PassageSocialAction.Send)

        assertEquals(emptyList<Long>(), posted.single().mentionedUserIds)
    }
}
