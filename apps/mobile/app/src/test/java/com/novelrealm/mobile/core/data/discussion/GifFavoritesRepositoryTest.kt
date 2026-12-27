package com.novelrealm.mobile.core.data.discussion

import androidx.core.content.edit
import com.novelrealm.client.api.GifFavoriteApi
import com.novelrealm.client.model.GifFavoriteRequest
import com.novelrealm.client.model.GifFavoriteResponse
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ALICE = "id/1"
private const val BOB = "id/2"
private const val CONFLICT = 409

class GifFavoritesRepositoryTest {

    private val preferences = InMemorySharedPreferences()
    private val api = FakeGifFavoriteApi().apply { member = ALICE }
    private var signedIn: String? = ALICE
    private val repository = GifFavoritesRepository(api, GifFavoritesStore(preferences, ALICE)) { signedIn }

    private val cat = gif(id = "cat", url = "https://gif/cat.gif")
    private val dog = gif(id = "dog", url = "https://gif/dog.gif")
    private val owl = gif(id = "owl", url = "https://gif/owl.gif")

    @Test
    fun theFirstSyncImportsTheDeviceFavouritesOnceThenFollowsTheServer() = runTest {
        preferences.edit { putString("favorites", """[{"id":"cat","url":"https://gif/cat.gif"}]""") }
        api.favorites[ALICE] = mutableListOf(gifFavorite("owl"))

        repository.sync()
        api.favorites.getValue(ALICE).removeAll { it.id == "cat" }
        repository.sync()

        assertEquals(listOf("list", "import cat", "list", "list"), api.calls)
        assertEquals(listOf(owl), repository.favorites().value)
    }

    @Test
    fun aToggleTheServerRefusesIsUndoneAndReturnsItsError() = runTest {
        api.refusal = CONFLICT

        val result = repository.toggle(cat)

        assertEquals(CONFLICT, (result as? ApiResult.Error)?.code)
        assertEquals(emptyList<Any>(), repository.favorites().value)
    }

    @Test
    fun aToggleWhoseAnswerDoesNotDecodeReachedTheServerAndIsNotSentAgain() = runTest {
        val undecoded = object : GifFavoriteApi by api {
            override suspend fun add(gifId: String, gifFavoriteRequest: GifFavoriteRequest): GifFavoriteResponse {
                api.add(gifId, gifFavoriteRequest)

                throw SerializationException("older contract")
            }
        }

        val store = GifFavoritesStore(preferences, ALICE)
        val repository = GifFavoritesRepository(undecoded, store) { signedIn }

        val result = repository.toggle(cat)

        assertTrue(result is ApiResult.Success)
        assertEquals(emptyList<GifFavoriteChange>(), store.pending(ALICE))
        assertEquals(listOf(cat), repository.favorites().value)
    }

    @Test
    fun aToggleMadeOfflineShowsAtOnceAndLeavesWithTheNextSync() = runTest {
        api.offline = true

        assertTrue(repository.toggle(cat) is ApiResult.Success)
        assertEquals(listOf(cat), repository.favorites().value)

        api.offline = false
        repository.sync()

        assertEquals(listOf("list", "add cat", "list"), api.calls)
        assertEquals(listOf("cat"), api.favorites.getValue(ALICE).map { it.id })
        assertEquals(listOf(cat), repository.favorites().value)
    }

    @Test
    fun oneFavouriteTooManyIsRefusedAtOnceOfflineTooAsTheServerWould() = runTest {
        api.favorites[ALICE] = MutableList(MAX_GIF_FAVORITES) { gifFavorite("full-$it") }
        repository.sync()
        api.offline = true

        val refusal = repository.toggle(cat) as ApiResult.Error

        assertEquals("GIF_FAVORITE_LIMIT" to mapOf("max" to "200"), refusal.reason to refusal.args)
        assertFalse(repository.favorites().value.any { it.id == "cat" })
        assertTrue(repository.toggle(gif(id = "full-3", url = "")) is ApiResult.Success)
        assertTrue(repository.toggle(cat) is ApiResult.Success)
    }

    @Test
    fun aListOfMessagesAsksAgainForTheFavouritesUntilOneAnswerCame() = runTest {
        api.offline = true
        repository.syncOnce()
        api.offline = false
        api.favorites[ALICE] = mutableListOf(gifFavorite("owl"))

        repository.syncOnce()
        repository.syncOnce()

        assertEquals(listOf(owl), repository.favorites().value)
        assertEquals(1, api.calls.count { it == "list" })
    }

    @Test
    fun theLastToggleOfAGifMadeOfflineIsTheOneSent() = runTest {
        api.favorites[ALICE] = mutableListOf(gifFavorite("dog"))
        repository.sync()
        api.offline = true

        repository.toggle(cat)
        repository.toggle(cat)
        repository.toggle(dog)
        api.offline = false
        repository.sync()

        assertEquals(emptyList<Any>(), api.favorites.getValue(ALICE))
        assertEquals(listOf("list", "list", "remove cat", "remove dog", "list"), api.calls)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun aTapInTheConversationBelongsToTheMemberWhoTappedBeforeTheBackgroundJobRuns() = runTest {
        val composer = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()), backgroundScope,
            repository)

        composer.toggleGifFavorite(cat) { error("Unexpected refusal") }
        signedIn = null
        repository.onSessionEnded()
        signedIn = BOB
        api.member = BOB
        runCurrent()

        assertTrue(api.favorites[BOB].isNullOrEmpty())
        assertTrue(repository.favorites().value.isEmpty())

        signedIn = ALICE
        api.member = ALICE
        repository.syncOnce()
        assertEquals(listOf(cat), repository.favorites().value)
    }

    @Test
    fun undoingAnOfflineFavoriteWhileTheListLoadsDoesNotSendTheOldAddition() = runTest {
        api.offline = true
        repository.toggle(cat)
        api.offline = false

        val resume = CompletableDeferred<Unit>()
        val waiting = waitingForList(resume)
        val sync = launch(start = CoroutineStart.UNDISPATCHED) { waiting.sync() }
        val tap = launch(start = CoroutineStart.UNDISPATCHED) { waiting.toggle(cat) }

        resume.complete(Unit)
        sync.join()
        tap.join()

        assertEquals(listOf("list", "remove cat"), api.calls)
        assertTrue(waiting.favorites().value.isEmpty())
    }

    private fun waitingForList(resume: CompletableDeferred<Unit>,
        store: GifFavoritesStore = GifFavoritesStore(preferences, ALICE)): GifFavoritesRepository {
        val remote = object : GifFavoriteApi by api {
            override suspend fun list() = api.list().also { resume.await() }
        }

        return GifFavoritesRepository(remote, store) { signedIn }
    }

    @Test
    fun aTapDuringTheFirstListIsSentOnceAndIsNotALegacyDeviceFavorite() = runTest {
        val resume = CompletableDeferred<Unit>()
        val waiting = waitingForList(resume)
        val sync = launch(start = CoroutineStart.UNDISPATCHED) { waiting.sync() }
        val tap = launch(start = CoroutineStart.UNDISPATCHED) { waiting.toggle(cat) }

        resume.complete(Unit)
        sync.join()
        tap.join()

        assertEquals(listOf("list", "add cat"), api.calls)
        assertEquals(listOf(cat), waiting.favorites().value)
    }

    @Test
    fun aSlowListCannotSendOfflineChangesOrAWaitingToggleUnderAnotherLogin() = runTest {
        val resume = CompletableDeferred<Unit>()
        val store = GifFavoritesStore(preferences, ALICE)
        val waiting = waitingForList(resume, store)

        repository.sync()
        api.offline = true
        waiting.toggle(cat)
        api.offline = false

        val sync = launch(start = CoroutineStart.UNDISPATCHED) { waiting.syncOnce() }
        val toggle = launch(start = CoroutineStart.UNDISPATCHED) { waiting.toggle(dog) }

        signedIn = BOB
        api.member = BOB
        resume.complete(Unit)
        sync.join()
        toggle.join()

        assertTrue(api.favorites[BOB].isNullOrEmpty())
        assertEquals(listOf("cat", "dog"), store.pending(ALICE).map { it.gif.id })

        signedIn = ALICE
        api.member = ALICE
        waiting.syncOnce()

        assertEquals(listOf(dog, cat), waiting.favorites().value)
        assertTrue(store.pending(ALICE).isEmpty())
    }

    @Test
    fun theNextSessionReloadsHeartsEvenWhenTheSameMemberReturns() = runTest {
        api.favorites[ALICE] = mutableListOf(gifFavorite("owl"))
        repository.syncOnce()

        val hearts = repository.favorites()

        repository.onSessionEnded()
        assertTrue(hearts.value.isEmpty())
        api.favorites[ALICE]?.clear()
        repository.syncOnce()

        assertTrue(repository.favorites().value.isEmpty())
    }

    @Test
    fun aLateToggleAnswerCannotRecreateTheErasedFavoritesFile() = runTest {
        val store = GifFavoritesStore(preferences, ALICE)
        val remote = object : GifFavoriteApi by api {
            override suspend fun add(gifId: String, gifFavoriteRequest: GifFavoriteRequest) =
                api.add(gifId, gifFavoriteRequest).also {
                    signedIn = null
                    store.forget(ALICE)
                }
        }

        GifFavoritesRepository(remote, store) { signedIn }.toggle(cat)

        assertFalse(preferences.contains("account/$ALICE"))
    }

    @Test
    fun anotherAccountNeverSeesTheFavouritesOfTheFirst() = runTest {
        repository.toggle(cat)
        signedIn = null

        assertEquals(emptyList<Any>(), repository.favorites().value)

        signedIn = BOB
        api.member = BOB
        repository.sync()

        assertEquals(emptyList<Any>(), repository.favorites().value)
        repository.toggle(owl)
        signedIn = ALICE
        assertEquals(listOf(cat), repository.favorites().value)
    }
}
