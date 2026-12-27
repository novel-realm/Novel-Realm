package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.comment.discussion.dispatch
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private val Gif =
    gif(id = "wave", url = "https://gifs.example.org/wave.gif").copy(previewUrl = "https://gifs.example.org/wave.png")

class PassageSocialViewModelGifTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun theGifButtonShowsOnlyWhenTheServerOffersGifs() = runTest {
        listOf(true, false).forEach { available ->
            val viewModel = viewModel(gifsAvailable = available)
            viewModel.dispatch(DiscussionAction.OpenComposer)

            assertEquals(available, viewModel.uiState.value.discussion.gifAvailable)
        }
    }

    @Test
    fun attachingAGifClosesThePickerAndRemovingItDetachesIt() = runTest {
        val viewModel = viewModel(gifsAvailable = true)

        viewModel.dispatch(DiscussionAction.OpenGifPicker)
        assertTrue(viewModel.uiState.value.discussion.gifPickerOpen)

        viewModel.dispatch(DiscussionAction.AttachGif(Gif))
        assertEquals(Gif, viewModel.uiState.value.discussion.attachedGif)
        assertFalse(viewModel.uiState.value.discussion.gifPickerOpen)

        viewModel.dispatch(DiscussionAction.RemoveGif)
        assertNull(viewModel.uiState.value.discussion.attachedGif)
    }

    @Test
    fun bothDiscussionsAwaitOneIdentityAndEachComposerRetriesGifAvailability() = runTest {
        val me = user(10, "Lecteur").copy(avatarUrl = "/avatar")
        val gate = CompletableDeferred<Unit>()
        var reads = 0
        val users = userRepository(FakeProfileApi().apply {
            onMe = {
                reads++
                gate.await()
                me
            }
        })

        var available = false
        val gifs = GifRepository(FakeGifApi().apply {
            onAvailability = {
                if (!available) throw IOException("offline")

                GifAvailabilityResponse(true)
            }
        })

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())
        val identity = DiscussionComposerStore(users, gifs, CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites())
        val chapter = ChapterCommentsViewModel(0, CommentRepository(FakeChapterCommentApi(),
            FakeChapterCommentFeedbackApi()), updates, identity)
        val passage = passage(updates, identity)

        gate.complete(Unit)
        assertEquals(1, reads)

        assertEquals(me.pseudo, passage(updates, identity).uiState.value.discussion.myPseudo)
        assertEquals(1, reads)

        val chapterState = chapter.uiState.value
        val passageState = passage.uiState.value
        val expected = Triple(me.id, me.avatarUrl, me.pseudo)
        assertEquals(expected, Triple(chapterState.myUserId, chapterState.myAvatarUrl, chapterState.myPseudo))
        assertEquals(expected, passageState.discussion.run { Triple(myUserId, myAvatarUrl, myPseudo) })
        assertFalse(chapterState.gifAvailable)

        available = true
        chapter.dispatch(DiscussionAction.StartNewThread)
        assertTrue(chapter.uiState.value.gifAvailable)
        assertFalse(passage.uiState.value.discussion.gifAvailable)

        passage.dispatch(DiscussionAction.OpenComposer)
        assertTrue(passage.uiState.value.discussion.gifAvailable)
    }

    @Test
    fun leavingTheReaderCancelsTheOldIdentityBeforeOpeningTheNextAccount() = runTest {
        val gate = CompletableDeferred<Unit>()
        val previous = user(10, "Lecteur")
        val current = user(11, "Voisin").copy(avatarUrl = "/voisin")
        val scope = CoroutineScope(mainDispatcherRule.dispatcher)
        val gifs = GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(false) } })
        val users = userRepository(FakeProfileApi().apply {
            onMe = {
                gate.await()
                previous
            }
        })

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())
        val first = DiscussionComposerStore(users, gifs, scope, signedInGifFavorites())
        val oldPassage = passage(updates, first)
        first.close()

        val nextUsers = userRepository(FakeProfileApi().apply { onMe = { current } })
        val newPassage = passage(updates, DiscussionComposerStore(nextUsers, gifs, scope, signedInGifFavorites()))
        gate.complete(Unit)

        assertNull(oldPassage.uiState.value.discussion.myUserId)

        val state = newPassage.uiState.value
        assertEquals(Triple(current.id, current.avatarUrl, current.pseudo),
            Triple(state.discussion.myUserId, state.discussion.myAvatarUrl, state.discussion.myPseudo))
    }

    private fun passage(
        updates: DiscussionUpdatesRepository,
        identity: DiscussionComposerStore,
    ): PassageSocialViewModel {
        val passages = PassageRepository(FakePassageActivityApi(), FakePassageCommentApi())

        return PassageSocialViewModel(0, passages, updates, identity, AnchorRepository(FakeAnnotationAnchorApi()))
    }

    private fun viewModel(gifsAvailable: Boolean): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
            GifRepository(
                FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(gifsAvailable) } },
            ),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return passage(updates, composer)
    }
}
