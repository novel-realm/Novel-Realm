package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import com.novelrealm.mobile.core.network.ApiResult
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response

abstract class OutboxFixture {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    protected var account: String? = "A"
    protected val signedIn = MutableStateFlow(true)
    protected val network = MutableStateFlow(true)
    protected var offline = true
    protected var gate: CompletableDeferred<Unit>? = null
    protected var expiring = false
    protected var unreadable = false
    protected var acceptedKey: String? = null
    protected var conflict = "POST_KEY_REUSED"
    protected var reading: (() -> Unit)? = null
    protected var signingOut: Thread? = null

    /** Each post the server received, with the account signed in when it arrived. */
    protected val received = mutableListOf<Pair<String?, String?>>()

    private val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun publish(idempotencyKey: String, createSocialPostRequest: CreateSocialPostRequest):
            SocialPostResponse {
            gate?.await()
            received += account to createSocialPostRequest.text

            if (expiring) expire()

            failure()?.let { throw it }

            if (idempotencyKey == acceptedKey) {
                val error = """{"code":"$conflict","message":"Already published"}"""

                throw HttpException(Response.error<Unit>(HTTP_CONFLICT, error.toResponseBody()))
            }

            return socialPost(received.size.toLong(), text = createSocialPostRequest.text)
        }

        private fun failure(): Exception? = when {
            offline -> IOException("offline")
            unreadable -> SerializationException("newer contract")
            else -> null
        }
    }

    protected val scope = CoroutineScope(dispatcher.dispatcher)
    protected val publications = SocialPublicationRepository(unusedApi(), unusedApi(), publication, unusedApi(),
        unusedApi())
    protected val published = publications.changes.filterIsInstance<PostChange.Published>().map { it.post }
    protected val outbox by lazy { outbox() }

    protected fun outbox() = PostOutboxRepository(scope, PostDraftStore(folder.root, { account }, "outbox"),
        OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications), signedIn, network = network)

    /**
     * Returns the account, while [reading] signs it out on another thread, as a sign-out between the read and its
     * use.
     */
    protected fun signOutWhileRead(): String? {
        val read = account
        val signOut = reading ?: return read

        reading = null
        signingOut = Thread(signOut).apply { start(); join(SIGN_OUT_WAIT_MILLIS) }

        return read
    }

    /** What the session store does on a sign-out, then on the sign-in of [next], in the same process. */
    protected fun switchAccount(next: String) {
        account = null
        signedIn.value = false
        outbox.onSessionEnded()
        dispatcher.dispatcher.scheduler.advanceUntilIdle()

        signIn(next)
    }

    protected fun signIn(next: String) {
        account = next
        signedIn.value = true
        dispatcher.dispatcher.scheduler.advanceUntilIdle()
    }

    /** What the network layer does when the server refuses the token of the call under way: the session ends first. */
    private fun expire(): Nothing {
        expiring = false
        account = null
        signedIn.value = false
        outbox.onSessionEnded()

        throw HttpException(Response.error<Unit>(HTTP_UNAUTHORIZED, "".toResponseBody()))
    }

    protected fun slotOf(owner: String) = PostDraftStore(folder.root, { owner }, "outbox")

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
        const val SIGN_OUT_WAIT_MILLIS = 300L
    }
}

class PostOutboxRepositoryNetworkTest : OutboxFixture() {
    @Test
    fun postsWrittenOfflineLeaveInOrderJustOnceWhenTheNetworkComesBack() {
        network.value = false
        outbox.send(PostDraft(text = "First"))
        outbox.send(PostDraft(text = "Second"))

        assertEquals(emptyList<Pair<String?, String?>>(), received)
        assertEquals(listOf(OutboxPhase.Queued, OutboxPhase.Queued), outbox.posts.value.map { it.phase })

        offline = false
        network.value = true
        network.value = false
        network.value = true

        assertEquals(listOf("A" to "First", "A" to "Second"), received)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun reconnectingSendsOnlyTheWaitingPostAndOnlyUnderItsOwnAccount() {
        val failed = PostDraft(text = "Needs attention")
        outbox.send(failed)
        network.value = false
        outbox.send(PostDraft(text = "Waiting"))

        switchAccount("B")
        offline = false
        network.value = true
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)

        switchAccount("A")

        assertEquals(listOf("A" to "Needs attention", "A" to "Waiting"), received)
        assertEquals(failed, outbox.held(failed.key))
    }

    @Test
    fun aConnectionLostDuringPublicationDoesNotRequireAManualRetry() {
        gate = CompletableDeferred()
        outbox.send(PostDraft(text = "On the way"))
        network.value = false
        gate?.complete(Unit)

        assertEquals(OutboxPhase.Queued, outbox.posts.value.single().phase)

        offline = false
        network.value = true
        assertEquals(2, received.size)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
    }
}

class PostOutboxRepositoryTest : OutboxFixture() {
    @Test
    fun aSecondPostWhileTheFirstIsOnItsWayGoesOutAfterIt() {
        offline = false
        gate = CompletableDeferred()
        outbox.send(PostDraft(text = "Premier"))
        outbox.send(PostDraft(text = "Second"))

        val waiting = outbox.posts.value.map { it.phase }
        gate?.complete(Unit)

        assertEquals(listOf(OutboxPhase.Sending(), OutboxPhase.Queued), waiting)
        assertEquals(listOf("A" to "Premier", "A" to "Second"), received)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aFailedPostHoldsBackNoneAndWaitsForItsOwnRetry() {
        val first = PostDraft(text = "Premier")
        outbox.send(first)

        offline = false
        outbox.send(PostDraft(text = "Second"))

        val left = outbox.posts.value
        outbox.retry(first.key)

        val failure = PostFailure.Request(ApiResult.Error(null, "offline"))
        assertEquals(listOf(OutboxPost(first, OutboxPhase.Failed(failure))), left)
        assertEquals(listOf("A" to "Premier", "A" to "Second", "A" to "Premier"), received)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
    }

    @Test
    fun theQueueComesBackInOrderAfterARestartAndEachPostIsAbandonedOnItsOwn() {
        val first = PostDraft(text = "Premier")
        val second = PostDraft(text = "Second")
        outbox.send(first)
        outbox.send(second)

        val restarted = outbox()
        val restored = restarted.posts.value
        restarted.abandon(first.key)

        val interrupted = OutboxPhase.Failed(PostFailure.Interrupted)
        assertEquals(listOf(OutboxPost(first, interrupted), OutboxPost(second, interrupted)), restored)
        assertEquals(listOf(OutboxPost(second, interrupted)), restarted.posts.value)
        assertEquals(listOf(second), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aFailedPostChangedInTheComposerKeepsItsPlaceAndKey() {
        val first = PostDraft(text = "Premier")
        val second = PostDraft(text = "Second")
        outbox.send(first)
        outbox.send(second)

        val held = outbox.held(first.key)
        outbox.update(first.copy(text = "Premier, corrigé"))

        val changed = outbox.posts.value.map { it.draft.text }
        offline = false
        outbox.send(first.copy(text = "Premier, enfin"))

        assertEquals(first, held)
        assertEquals(listOf("Premier, corrigé", "Second"), changed)
        assertEquals("A" to "Premier, enfin", received.last())
        assertEquals(listOf(second.key), outbox.posts.value.map { it.key })
    }

    @Test
    fun anEditedInterruptedPostAlreadyAcceptedKeepsTheEditsForAnExplicitNewPublicationOnly() {
        val original = PostDraft(text = "First")
        slotOf("A").saveQueue(listOf(original), "A")
        offline = false
        acceptedKey = original.key
        outbox.send(requireNotNull(outbox.held(original.key)).copy(text = "Updated"))

        val restarted = outbox()
        val edits = restarted.posts.value.single().draft
        assertNotEquals(original.key, edits.key)
        assertEquals("Updated", edits.text)
        restarted.retry(edits.key)
        assertEquals(listOf("A" to "Updated"), received)

        restarted.send(edits)
        assertEquals(listOf("A" to "Updated", "A" to "Updated"), received)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aPostRemovedSinceItsPublicationOnlyLeavesAgainWhenTheMemberPublishesItAnew() {
        val removed = PostDraft(text = "Retirée", images = listOf(DraftImage(folder.newFile().path, 1, 1, mediaId = 3)))
        offline = false
        conflict = "POST_REMOVED"
        acceptedKey = removed.key
        outbox.send(removed)

        val held = outbox.posts.value.single()
        outbox.retry(held.key)

        assertEquals(false, held.canRetry)
        assertNotEquals(removed.key, held.key)
        assertEquals(listOf<Long?>(null), held.draft.images.map { it.mediaId })
        assertEquals(1, received.size)
        assertEquals(false, outbox().posts.value.single().canRetry)

        outbox.send(held.draft.copy(images = emptyList()))
        assertEquals(2, received.size)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun anUnreadableAnswerEndsThePostAndAsksForTheFilInsteadOfShowingIt() {
        var reloads = 0
        offline = false
        unreadable = true
        scope.launch { outbox.sentUnread.collect { reloads++ } }
        outbox.send(PostDraft(text = "En ligne"))

        assertEquals(1, reloads)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aRecoveredQuoteKeepsItsCaptionAndOffersReviewInsteadOfPublishingTheCardTwice() {
        val card = DraftCard(7, CardPassage("The sea", 2, "Book", null, 3, "The shore"))
        val draft = PostDraft(text = "Edited caption", card = card)
        offline = false
        acceptedKey = draft.key
        outbox.send(draft)

        val held = outbox.posts.value.single()
        assertEquals(true, held.reviewQuote)
        assertEquals(false, held.canRetry)
        assertEquals(draft.text, held.draft.text)
        outbox.send(held.draft.copy(card = null))

        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun anEditedImagePostKeepsTheFileButDoesNotReuseTheOriginalPostsMedia() {
        val image = DraftImage(folder.newFile().path, 100, 100, mediaId = 12)
        val draft = PostDraft(text = "Edited caption", images = listOf(image))
        offline = false
        acceptedKey = draft.key
        outbox.send(draft)

        val edits = slotOf("A").loadQueue("A").single()
        assertEquals(listOf(image.copy(mediaId = null)), edits.images)
        assertEquals(true, java.io.File(image.path).exists())
    }

    @Test
    fun aDuplicateQuoteDoesNotTurnIntoANewPublication() {
        val card = DraftCard(7, CardPassage("The sea", 2, "Book", null, 3, "The shore"))
        val draft = PostDraft(text = "Quote", card = card)
        offline = false
        conflict = "QUOTE_ALREADY_POSTED"
        acceptedKey = draft.key
        outbox.send(draft)

        assertEquals(draft, outbox.held(draft.key))
        assertEquals(false, outbox.posts.value.single().canRetry)
        assertEquals(listOf(draft), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aFailedPostIsNeitherShownNorSentNorReclaimedUnderTheNextAccount() {
        val draft = PostDraft(text = "Le texte de A")
        outbox.send(draft)

        switchAccount("B")

        val shown = outbox.posts.value
        outbox.retry(draft.key)

        val reclaimed = outbox.held(draft.key)
        outbox.abandon(draft.key)

        assertEquals(emptyList<OutboxPost>(), shown)
        assertNull(reclaimed)
        assertEquals(listOf("A" to "Le texte de A"), received)
        assertEquals(listOf("Le texte de A"), slotOf("A").loadQueue("A").map { it.text })
    }

    @Test
    fun aFailedPostComesBackToItsAuthorAfterAnotherAccount() {
        val draft = PostDraft(text = "Le texte de A")
        outbox.send(draft)

        switchAccount("B")
        switchAccount("A")

        val restored = outbox.posts.value
        offline = false
        outbox.retry(draft.key)

        assertEquals(listOf(OutboxPost(draft, OutboxPhase.Failed(PostFailure.Interrupted))), restored)
        assertEquals(listOf("A" to "Le texte de A", "A" to "Le texte de A"), received)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aPostCutBySignOutStaysWithItsAuthorAndNeverGoesUnderTheNext() {
        offline = false
        gate = CompletableDeferred()
        outbox.send(PostDraft(text = "Le texte de A"))
        outbox.send(PostDraft(text = "Le suivant de A"))

        switchAccount("B")
        gate?.complete(Unit)
        dispatcher.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
        assertEquals(emptyList<Pair<String?, String?>>(), received)
        assertEquals(listOf("Le texte de A", "Le suivant de A"), slotOf("A").loadQueue("A").map { it.text })
    }

    @Test
    fun aSentPostIsNotShownToTheNextAccount() {
        val seenByA = mutableListOf<SocialPostResponse>()
        val seenByB = mutableListOf<SocialPostResponse>()
        offline = false
        scope.launch { published.collect { seenByA += it } }
        outbox.send(PostDraft(text = "Le texte de A"))

        switchAccount("B")
        scope.launch { published.collect { seenByB += it } }

        assertEquals(listOf(socialPost(1, text = "Le texte de A")), seenByA)
        assertEquals(emptyList<SocialPostResponse>(), seenByB)
        assertEquals(emptyList<OutboxPost>(), outbox.posts.value)
    }

    @Test
    fun anOutboxBuiltSignedOutOffersTheFailedPostWhenItsAuthorSignsIn() {
        val draft = PostDraft(text = "Le texte de A")
        slotOf("A").saveQueue(listOf(draft), "A")
        account = null
        signedIn.value = false

        val signedOut = outbox.posts.value
        signIn("A")

        assertEquals(emptyList<OutboxPost>(), signedOut)
        assertEquals(listOf(OutboxPost(draft, OutboxPhase.Failed(PostFailure.Interrupted))), outbox.posts.value)
    }

    @Test
    fun aSessionExpiredByThePublishItselfKeepsThePostForItsAuthor() {
        val draft = PostDraft(text = "Le texte de A")
        offline = false
        expiring = true
        outbox.send(draft)

        val expired = outbox.posts.value
        signIn("A")

        val restored = outbox.posts.value
        outbox.retry(draft.key)

        assertEquals(emptyList<OutboxPost>(), expired)
        assertEquals(listOf(OutboxPost(draft, OutboxPhase.Failed(PostFailure.Interrupted))), restored)
        assertEquals(listOf("A" to "Le texte de A", "A" to "Le texte de A"), received)
        assertEquals(emptyList<PostDraft>(), slotOf("A").loadQueue("A"))
    }

    @Test
    fun aSignInSeenLateByTheOutboxNeverShowsThePostOnceItsAuthorSignedOut() {
        slotOf("A").saveQueue(listOf(PostDraft(text = "Le texte de A")), "A")
        account = null
        signedIn.value = false

        val late = PostOutboxRepository(scope, PostDraftStore(folder.root, { signOutWhileRead() }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications), signedIn)
        account = "A"
        reading = { account = null; late.onSessionEnded() }
        signedIn.value = true
        signingOut?.join()
        account = "B"

        assertEquals(emptyList<OutboxPost>(), late.posts.value)
    }
}
