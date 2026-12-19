package com.novelrealm.mobile.feature.profile.paging

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND

/**
 * [refreshing] is true while the first page loads again over what the list already shows: the list keeps its rows, and
 * the first answer replaces them.
 */
data class ProfilePage<T>(
    val items: List<T> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = true,
    val error: ApiResult.Error? = null,
    val revealing: Set<Long> = emptySet(),
    val revealErrors: Map<Long, ApiResult.Error> = emptyMap(),
    val refreshing: Boolean = false,
) {
    internal val empty: Boolean get() = items.isEmpty() && cursor == null && (!loading || refreshing) && error == null
}

internal data class ProfileSlice<T>(val items: List<T>, val cursor: String?)

internal class ProfilePager<T>(
    private val scope: CoroutineScope,
    private val key: (T) -> Long,
    private val fetch: suspend (String?) -> ApiResult<ProfileSlice<T>>,
) {
    private val current = MutableStateFlow(ProfilePage<T>())
    val page = current.asStateFlow()
    private var request: Job? = null
    private var revision = 0L
    private var depth = 0
    private val hidden = mutableSetOf<Long>()

    fun isHidden(id: Long) = id in hidden

    fun visibility(id: Long, hide: Boolean) {
        if (hide) {
            hidden.add(id)
            change { items -> items.filterNot { key(it) == id } }
        } else {
            hidden.remove(id)
            refresh()
        }
    }

    fun load(first: Boolean) {
        val cursor = if (first) null else current.value.cursor ?: return

        if (!first && current.value.loading) return

        request?.cancel()

        if (first) revision++
        current.update { if (first) it.restarted() else it.copy(loading = true, error = null) }
        request = scope.launch {
            val result = fetch(cursor)

            deepened(result, first)
            current.update { it.withPage(result, first) }
        }
    }

    /**
     * Reads again every page the list holds, keeping its rows on screen meanwhile: a return to the list keeps the place
     * of a member far down it, as a first load would not.
     */
    fun refresh() {
        val pages = depth.coerceAtLeast(1)

        request?.cancel()
        revision++
        current.update { it.restarted() }
        request = scope.launch {
            val result = readPages(pages)
            current.update { it.withPage(result, first = true) }
        }
    }

    private fun deepened(result: ApiResult<*>, first: Boolean) {
        if (result is ApiResult.Success) depth = if (first) 1 else depth + 1
    }

    /** The first [pages] pages as one slice, with the cursor after the last; fewer when the list ends sooner. */
    private suspend fun readPages(pages: Int): ApiResult<ProfileSlice<T>> {
        val items = mutableListOf<T>()
        var cursor: String? = null
        var read = 0

        do {
            val slice = when (val result = fetch(cursor)) {
                is ApiResult.Error -> return result
                is ApiResult.Success -> result.data
            }

            items += slice.items
            cursor = slice.cursor
            read++
        } while (read < pages && cursor != null)

        depth = read

        return ApiResult.Success(ProfileSlice(items, cursor))
    }

    /** What the list keeps while its first page loads again: its rows, or the placeholder of an empty list. */
    private fun ProfilePage<T>.restarted(): ProfilePage<T> {
        val shown = items.isNotEmpty() || empty

        return if (shown) ProfilePage(items, cursor, refreshing = true) else ProfilePage()
    }

    private fun ProfilePage<T>.withPage(result: ApiResult<ProfileSlice<T>>, first: Boolean) = when (result) {
        is ApiResult.Success -> {
            val incoming = result.data.items.filterNot { key(it) in hidden }
            copy(items = ((if (first) emptyList() else items) + incoming).distinctBy(key),
                cursor = result.data.cursor, loading = false, error = null, refreshing = false)
        }
        is ApiResult.Error -> when {
            result.code in accessDenied -> ProfilePage(loading = false, error = result)
            refreshing -> copy(loading = false, refreshing = false)
            else -> copy(loading = false, error = result)
        }
    }

    /** Changes the items loaded, after a write the server confirmed, without loading them again. */
    fun change(transform: (List<T>) -> List<T>) {
        current.update { it.copy(items = transform(it.items)) }
    }

    fun reveal(id: Long, fetchItem: suspend () -> ApiResult<T>) {
        if (id in current.value.revealing) return

        val generation = revision
        current.update { it.copy(revealing = it.revealing + id, revealErrors = it.revealErrors - id) }
        scope.launch {
            val result = fetchItem()

            if (generation != revision) return@launch

            current.update { it.copy(revealing = it.revealing - id).withReveal(id, result) }
        }
    }

    private fun ProfilePage<T>.withReveal(id: Long, result: ApiResult<T>) = when (result) {
        is ApiResult.Success -> copy(items = items.map { if (key(it) == id) result.data else it })
        is ApiResult.Error -> if (result.code in accessDenied) {
            copy(items = items.filterNot { key(it) == id }, error = result)
        } else copy(revealErrors = revealErrors + (id to result))
    }
}

private val accessDenied = setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE)
