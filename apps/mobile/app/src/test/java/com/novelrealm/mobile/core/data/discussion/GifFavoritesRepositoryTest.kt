package com.novelrealm.mobile.core.data.discussion

import androidx.core.content.edit
import com.novelrealm.client.api.GifFavoriteApi
import com.novelrealm.client.model.GifFavoriteRequest
import com.novelrealm.client.model.GifFavoriteResponse
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.InMemorySharedPreferences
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
