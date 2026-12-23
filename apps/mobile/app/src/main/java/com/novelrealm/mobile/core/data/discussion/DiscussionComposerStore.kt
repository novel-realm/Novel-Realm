package com.novelrealm.mobile.core.data.discussion

import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal class DiscussionComposerStore(private val users: UserRepository, private val gifs: GifRepository,
    private val scope: CoroutineScope, private val gifFavorites: GifFavoritesRepository) : AutoCloseable {
    private var profile: Deferred<ApiResult<UserResponse>>? = null

    suspend fun mentionSuggestions(place: MentionPlace, query: String) = users.mentionSuggestions(place, query)

    suspend fun gifsAvailable() = gifs.isAvailable()

    /** The reader's favourite GIFs, which the hearts on the GIFs of the messages show; synced once per member. */
    fun gifFavorites(): StateFlow<List<GifResponse>> {
        val favorites = gifFavorites.favorites()

        scope.launch { gifFavorites.syncOnce() }

        return favorites
    }

    /**
     * Adds [gif] to the reader's favourites or takes it out, at once; the request outlives the panel. A refusal, after
     * which nothing changed, reaches [onRefused].
     */
    fun toggleGifFavorite(gif: GifResponse, onRefused: (ApiResult.Error) -> Unit) {
        scope.launch {
            val result = gifFavorites.toggle(gif)

            if (result is ApiResult.Error) onRefused(result)
        }
    }

    suspend fun currentUser(): ApiResult<UserResponse> {
        val request = synchronized(this) {
            profile ?: scope.async(start = CoroutineStart.LAZY) { users.getMe() }.also { profile = it }
        }

        return request.await().also { result ->
            if (result is ApiResult.Error) synchronized(this) {
                if (profile === request) profile = null
            }
        }
    }

    @Synchronized
    override fun close() {
        profile?.cancel()
        profile = null
    }
}
