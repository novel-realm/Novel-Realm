package com.novelrealm.mobile.core.data.discussion

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.novelrealm.client.model.GifResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val FILE_NAME = "novelrealm_gif_favorites"
private const val KEY_DEVICE_FAVORITES = "favorites"
private const val ACCOUNT_PREFIX = "account/"

/**
 * A favourite added ([favorite] true) or removed on the device that the server has not acknowledged yet. [index] is
 * where a removed GIF stood, so that a refusal puts it back in its place.
 */
@Serializable
data class GifFavoriteChange(val gif: StoredGif, val favorite: Boolean, val index: Int = 0)

/**
 * What the device holds of one member's favourites: the server's list with the changes not sent yet applied, those
 * changes, one per GIF, and whether the favourites kept on the device before the server did were sent.
 */
@Serializable
private data class AccountFavorites(
    val favorites: List<StoredGif> = emptyList(),
    val pending: List<GifFavoriteChange> = emptyList(),
    val imported: Boolean = false,
)

/**
 * The cache of the favourite GIFs of the signed-in member, the most recent first, by account: a member signing in on
 * a shared phone never sees another's. [favorites] follows the account [select] last chose.
 *
 * Before the server kept them, the favourites lived on the device alone, for whoever was signed in: the first account
 * to sync sends them to the server, once, and they leave the device.
 */
class GifFavoritesStore internal constructor(storage: SharedPreferences, account: String?) {

    constructor(context: Context, account: String?) :
        this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE), account)

    private val saved = SavedFavorites(storage)
    private var selected: String? = account

    private val mutableFavorites = MutableStateFlow(account?.let { saved.read(it).favorites.toGifs() }.orEmpty())
    val favorites: StateFlow<List<GifResponse>> = mutableFavorites.asStateFlow()

    fun isFavorite(id: String): Boolean = mutableFavorites.value.any { it.id == id }

    fun forget(account: String) = saved.forget(account)

    /** Shows the favourites of [account], none while signed out. */
    @Synchronized
    fun select(account: String?) {
        if (account == selected) return

        selected = account
        mutableFavorites.value = account?.let { saved.read(it).favorites.toGifs() }.orEmpty()
    }

    /**
     * Adds or removes [gif] at once, and queues the change for the server; null for a GIF without an id. A favourite
     * is found by its id or its URL, since a GIF saved from a message may have another id than the picker's, and it
     * is removed under the id it was saved with.
     */
    @Synchronized
    fun toggle(account: String, gif: GifResponse): GifFavoriteChange? {
        if (gif.id.isBlank()) return null

        val current = saved.read(account)
        val index = current.favorites.indexOfFirst { gif.isOf(it.id, it.url) }
        val held = current.favorites.getOrNull(index)
        val change = GifFavoriteChange(held ?: gif.toStored(), favorite = held == null, index = index.coerceAtLeast(0))

        write(account, current.copy(favorites = current.favorites.applying(change), pending = current.queue(change)))

        return change
    }

    fun pending(account: String): List<GifFavoriteChange> = saved.read(account).pending

    /** The server took [change]: it leaves the queue, unless the GIF was toggled again meanwhile. */
    @Synchronized
    fun delivered(account: String, change: GifFavoriteChange) {
        val current = saved.read(account)

        write(account, current.copy(pending = current.pending - change))
    }

    /** The server refused [change] for good: the favourites go back to what they were, unless toggled since. */
    @Synchronized
    fun rollBack(account: String, change: GifFavoriteChange) {
        val current = saved.read(account)

        if (change !in current.pending) return

        val favorites = current.favorites.reverting(change)

        write(account, current.copy(favorites = favorites, pending = current.pending - change))
    }

    /** The favourites kept on the device before the server did, still to send for [account]; empty once sent. */
    fun deviceFavorites(account: String): List<GifResponse> {
        val current = saved.read(account)

        if (current.imported) return emptyList()

        val queued = current.pending.mapTo(mutableSetOf()) { it.gif.id }

        return current.favorites.filterNot { it.id in queued }.toGifs()
    }

    /** The device's own favourites reached the server, or never will: no account sends them again. */
    @Synchronized
    fun imported(account: String) {
        write(account, saved.read(account).copy(imported = true))
        saved.forgetDeviceFavorites()
    }

    /** The list of the server, with the changes it has not taken yet applied on top: the last change of a GIF wins. */
    @Synchronized
    fun replace(account: String, server: List<GifResponse>) {
        val current = saved.read(account)
        val merged = current.pending.fold(server.map { it.toStored() }) { list, change -> list.applying(change) }

        write(account, current.copy(favorites = merged))
    }

    private fun write(account: String, value: AccountFavorites) {
        saved.write(account, value)

        if (account == selected) mutableFavorites.value = value.favorites.toGifs()
    }
}

/** The favourites of every account as the preferences keep them, and those the device kept before the server did. */
private class SavedFavorites(private val storage: SharedPreferences) {
    fun forget(account: String) = storage.edit { remove(ACCOUNT_PREFIX + account) }

    private val json = Json { ignoreUnknownKeys = true }

    // An account the device never synced starts from the favourites kept on the device. Unreadable favourites, from a
    // changed format or a corrupted file, start an empty list rather than break the picker.
    fun read(account: String): AccountFavorites {
        val stored = storage.getString(ACCOUNT_PREFIX + account, null)
            ?: return AccountFavorites(favorites = readDeviceFavorites())

        return runCatching { json.decodeFromString(AccountFavorites.serializer(), stored) }
            .getOrDefault(AccountFavorites())
    }

    fun write(account: String, value: AccountFavorites) {
        storage.edit { putString(ACCOUNT_PREFIX + account, json.encodeToString(AccountFavorites.serializer(), value)) }
    }

    fun forgetDeviceFavorites() {
        storage.edit { remove(KEY_DEVICE_FAVORITES) }
    }

    private fun readDeviceFavorites(): List<StoredGif> {
        val stored = storage.getString(KEY_DEVICE_FAVORITES, null) ?: return emptyList()

        return runCatching { json.decodeFromString(ListSerializer(StoredGif.serializer()), stored) }
            .getOrDefault(emptyList())
    }
}

private fun AccountFavorites.queue(change: GifFavoriteChange): List<GifFavoriteChange> =
    pending.filterNot { it.gif.id == change.gif.id } + change

private fun List<StoredGif>.applying(change: GifFavoriteChange): List<StoredGif> {
    val others = filterNot { it.id == change.gif.id }

    return if (change.favorite) listOf(change.gif) + others else others
}

private fun List<StoredGif>.reverting(change: GifFavoriteChange): List<StoredGif> {
    val others = filterNot { it.id == change.gif.id }

    if (change.favorite) return others

    return others.toMutableList().apply { add(change.index.coerceIn(0, size), change.gif) }
}

private fun List<StoredGif>.toGifs(): List<GifResponse> = map { it.toGif() }

/**
 * The format the favourites are saved in on the device. Its fields have defaults, which the encoder leaves out of the
 * JSON when a value equals them: the API model, whose fields are all required, could not read those entries back.
 */
@Serializable
data class StoredGif(
    val id: String = "",
    val url: String = "",
    val previewUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

internal fun StoredGif.toGif(): GifResponse =
    GifResponse(height = height, id = id, previewUrl = previewUrl, url = url, width = width)

/** A GIF saved from a message may have another id than the one of the picker, for the same URL. */
internal fun GifResponse.isOf(id: String, url: String): Boolean = id == this.id || url.isNotBlank() && url == this.url

internal fun GifResponse.toStored(): StoredGif =
    StoredGif(id = id, url = url, previewUrl = previewUrl, width = width, height = height)
