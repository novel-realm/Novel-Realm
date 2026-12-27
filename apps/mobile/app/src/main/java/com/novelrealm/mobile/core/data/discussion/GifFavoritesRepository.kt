package com.novelrealm.mobile.core.data.discussion

import com.novelrealm.client.api.GifFavoriteApi
import com.novelrealm.client.model.GifFavoriteImportRequest
import com.novelrealm.client.model.GifFavoriteRequest
import com.novelrealm.client.model.GifFavoriteResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.network.writeFate
import java.net.HttpURLConnection.HTTP_CONFLICT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The favourites a member keeps at most, the API's `GifFavoriteService.MAX_FAVORITES`. */
internal const val MAX_GIF_FAVORITES = 200

/**
 * The favourite GIFs of the signed-in member, kept by the server and cached on the device by account ([account] names
 * the signed-in one, null while signed out).
 *
 * A toggle shows at once and is sent in the background. A failure for now, by [writeFate], leaves it in the queue of
 * the store until the next [sync]; the server refusing it for good undoes it, and its error is returned for a
 * notice. One favourite too many is refused here, in the server's words: offline it would show, then vanish without
 * a word. The last toggle of a GIF wins. The first [sync] of an account sends the favourites the device kept on its
 * own, once; from then on the device follows the server.
 */
class GifFavoritesRepository(
    private val api: GifFavoriteApi,
    private val store: GifFavoritesStore,
    private val account: () -> String?,
) : SessionScoped {
    private val sending = Mutex()

    @Volatile
    private var synced: String? = null

    override fun onSessionEnded() {
        synced = null
        store.select(null)
    }

    /** The favourites of the signed-in member, the most recent first; reading them switches the cache to them. */
    fun favorites(): StateFlow<List<GifResponse>> {
        store.select(account())

        return store.favorites
    }

    /** Success also when the change waits to be sent again; an error once it was refused, and shows no more. */
    suspend fun toggle(gif: GifResponse): ApiResult<Unit> {
        val member = account() ?: return ApiResult.Success(Unit)

        store.select(member)

        return when {
            !store.favorites.value.hasRoomFor(gif) -> limitReached()
            else -> store.toggle(member, gif)?.let { sending.withLock { settle(member, it) } }
                ?: ApiResult.Success(Unit)
        }
    }

    /**
     * Sends the device's own favourites once, then the queued changes, then takes the server's list: the list it
     * started from when there was nothing to send, as when the reader opens, else the list once they are sent.
     */
    suspend fun sync(): ApiResult<Unit> = refresh(once = false)

    /**
     * [sync] unless it already succeeded in this session: a list of messages shows
     * its hearts right without asking the server each time it opens. The picker still syncs each time.
     */
    suspend fun syncOnce(): ApiResult<Unit> = refresh(once = true)

    private suspend fun refresh(once: Boolean): ApiResult<Unit> {
        val member = account()

        return sending.withLock {
            val alreadySynced = once && member == synced

            if (member == null || member != account() || alreadySynced) return@withLock ApiResult.Success(Unit)

            store.select(member)

            // Taps during the request show immediately but already have a sender waiting for this lock.
            val queued = store.pending(member).toSet()

            when (val listed = request(member) { api.list() }) {
                is ApiResult.Success -> settleWith(member, listed, queued)
                is ApiResult.Error -> listed
                null -> ApiResult.Success(Unit)
            }
        }
    }

    private suspend fun settleWith(member: String, listed: ApiResult.Success<List<GifFavoriteResponse>>,
        queued: Set<GifFavoriteChange>): ApiResult<Unit> {
        val held = listed.data.mapTo(HashSet()) { it.id }
        val missing = store.deviceFavorites(member).filterNot { it.id in held }
            .take((MAX_GIF_FAVORITES - held.size).coerceAtLeast(0))
        val pending = if (queued.isEmpty()) emptyList() else store.pending(member).filter { it in queued }
        val unchanged = pending.isEmpty() && missing.isEmpty()
        val failure = importDeviceFavorites(member, missing) ?: flush(member, pending)

        if (failure != null) return failure

        return when (val result = if (unchanged) listed else request(member) { api.list() }) {
            is ApiResult.Success -> {
                synced = member
                ApiResult.Success(store.replace(member, result.data.map { it.toGif() }))
            }

            is ApiResult.Error -> result
            null -> ApiResult.Success(Unit)
        }
    }

    // Sends can wait behind a sync in the application scope. Leave interrupted changes queued for their owner.
    private suspend fun <T> request(member: String, call: suspend () -> T): ApiResult<T>? {
        if (member != account()) return null

        return safeApiCall(call).takeIf { member == account() }
    }

    // The favourites the server already has keep their place; the others fill the room left under the cap. A refusal
    // is final, and they are not offered again.
    private suspend fun importDeviceFavorites(member: String, missing: List<GifResponse>): ApiResult.Error? {
        val result = if (missing.isEmpty()) ApiResult.Success(Unit) else request(member) {
            api.importAll(GifFavoriteImportRequest(missing.map { it.toRequest() }))
        }

        if (result is ApiResult.Error && result.isTransient) return result

        if (result != null) store.imported(member)

        return null
    }

    // A change the server refuses is dropped: the list of the server, taken next, shows what it kept.
    private suspend fun flush(member: String, queued: List<GifFavoriteChange>): ApiResult.Error? {
        for (change in queued) {
            val result = request(member) { api.applyChange(change) } ?: break

            if (result is ApiResult.Error && result.isTransient) return result

            store.delivered(member, change)
        }

        return null
    }

    private suspend fun settle(member: String, change: GifFavoriteChange): ApiResult<Unit> {
        if (change !in store.pending(member)) return ApiResult.Success(Unit)

        val result = request(member) { api.applyChange(change) }

        return when (result?.writeFate) {
            WriteFate.Delivered -> ApiResult.Success(Unit).also { store.delivered(member, change) }
            WriteFate.Later, null -> ApiResult.Success(Unit)
            WriteFate.Refused -> result.also { store.rollBack(member, change) }
        }
    }
}

// Record the tap under the current login before the background dispatcher can yield to another session.
internal fun GifFavoritesRepository.toggleIn(scope: CoroutineScope, gif: GifResponse,
    onRefused: (ApiResult.Error) -> Unit) {
    scope.launch(start = CoroutineStart.UNDISPATCHED) {
        val result = toggle(gif)

        if (result is ApiResult.Error) onRefused(result)
    }
}

/** The answer of the server to a favourite past the limit, which the notices already word. */
private fun limitReached() = ApiResult.Error(HTTP_CONFLICT, "", reason = "GIF_FAVORITE_LIMIT",
    args = mapOf("max" to MAX_GIF_FAVORITES.toString()))

private suspend fun GifFavoriteApi.applyChange(change: GifFavoriteChange) {
    val gif = change.gif

    if (change.favorite) add(gif.id, gif.toGif().toRequest()) else remove(gif.id)
}

private fun GifResponse.toRequest(): GifFavoriteRequest =
    GifFavoriteRequest(height = height, id = id, previewUrl = previewUrl, url = url, width = width)

private fun GifFavoriteResponse.toGif(): GifResponse =
    GifResponse(height = height, id = id, previewUrl = previewUrl, url = url, width = width)

/** Whether the member may keep [gif] too; taking one out always has room. */
private fun List<GifResponse>.hasRoomFor(gif: GifResponse): Boolean =
    size < MAX_GIF_FAVORITES || any { gif.isOf(it.id, it.url) }
