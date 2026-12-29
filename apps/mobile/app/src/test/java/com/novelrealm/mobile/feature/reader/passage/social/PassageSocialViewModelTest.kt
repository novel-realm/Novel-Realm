package com.novelrealm.mobile.feature.reader.passage.social

import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.ReactToPassageRequest
import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.data.passage.emojiTally
import com.novelrealm.mobile.core.data.passage.passageReaction
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val BLOCK = 3
private const val FIRE = "🔥"
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

class PassageSocialViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val notificationApi = FakeNotificationApi()
    private var activity = chapterActivity()
    private var reaction = passageReaction(BLOCK)
    private var failure: Exception? = null

    private var activityRequests = 0
    private val reactions = mutableListOf<ReactToPassageRequest>()

    private val passageActivityApi = FakePassageActivityApi().apply {
        onActivity = {
            activityRequests++
            answer(activity)
        }

        onReact = { body ->
            reactions += body
            answer(reaction)
        }
    }

    private val profileApi = FakeProfileApi().apply { onMe = { throw IOException("offline") } }
    private val gifApi = FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(true) } }

    private fun viewModel(chapterId: Long = CHAPTER_ID): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(profileApi),
            GifRepository(gifApi),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository(notificationApi))

        return PassageSocialViewModel(chapterId, PassageRepository(passageActivityApi, FakePassageCommentApi()),
            updates, composer, AnchorRepository(FakeAnnotationAnchorApi()))
    }

    private fun <T> answer(value: T): T = failure?.let { throw it } ?: value

    @Test
    fun onlyAReportedVisibleMessageAcknowledgesItsNotifications() = runTest {
        val seen = mutableListOf<Pair<SourceKind, Long>>()
        notificationApi.onMarkCommentRead = { kind, id ->
            seen += kind to id
            NotificationReadResponse(1, 0)
        }

        val viewModel = viewModel()
        assertEquals(0, seen.size)
        viewModel.dispatch(DiscussionAction.Seen(42L))

        assertEquals(listOf(SourceKind.PASSAGE_COMMENT to 42L), seen)
    }

    @Test
    fun theActivityOfTheChapterLoadsWhenItOpens() = runTest {
        val block = blockActivity(BLOCK, commentCount = 2)
        activity = chapterActivity(blocks = listOf(block), orphanedComments = 4)

        val state = viewModel().uiState.value

        assertEquals(mapOf(BLOCK to block), state.activity)
        assertEquals(4L, state.orphanedComments)
    }

    @Test
    fun withoutAChapterNoActivityIsRequested() = runTest {
        viewModel(chapterId = 0)

        assertEquals(0, activityRequests)
    }

    @Test
    fun theRainPlaysWhenAnEmojiIsAddedButNotWhenItIsRemoved() = runTest {
        val viewModel = viewModel()

        viewModel.uiState.test {
            assertNull(awaitItem().celebration)

            reaction = passageReaction(BLOCK, listOf(FIRE), listOf(emojiTally(FIRE, 1)))
            viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))
            assertEquals(FIRE, awaitItem().celebration)

            viewModel.onAction(PassageSocialAction.CelebrationShown)
            assertNull(awaitItem().celebration)

            reaction = passageReaction(BLOCK)
            viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

            val removed = awaitItem()
            assertNull(removed.celebration)
            assertEquals(emptyMap<Int, BlockActivityResponse>(), removed.activity)
        }

        assertEquals(listOf(true, false).map { ReactToPassageRequest(BLOCK, FIRE, active = it) }, reactions)
    }

    @Test
    fun aFailedReactionToABlockIsShownOnThePageUntilItIsSeen() = runTest {
        failure = IOException()

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.reactionError)
        assertNull(viewModel.uiState.value.discussion.actionError)

        viewModel.onAction(PassageSocialAction.ReactionErrorShown)
        assertNull(viewModel.uiState.value.reactionError)
    }

    @Test
    fun aReactionStillWaitingForTheNetworkIsSentOnceTheNextChapterHasOpened() = runTest {
        val connected = CompletableDeferred<Unit>()
        val chapter = ViewModelStore()
        val viewModel = viewModel()

        chapter.put("passages", viewModel)
        passageActivityApi.onReact = { body ->
            connected.await()
            reactions += body
            reaction
        }

        viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))
        chapter.clear()
        connected.complete(Unit)

        assertEquals(listOf(ReactToPassageRequest(BLOCK, FIRE, active = true)), reactions)
    }
}
