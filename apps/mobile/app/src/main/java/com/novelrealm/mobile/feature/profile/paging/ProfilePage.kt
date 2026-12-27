package com.novelrealm.mobile.feature.profile.paging

import com.novelrealm.mobile.core.data.paging.ListSlice
import com.novelrealm.mobile.core.data.paging.READ_AGAIN_ROWS
import com.novelrealm.mobile.core.data.paging.over
import com.novelrealm.mobile.core.data.paging.readAgain
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.profile.pager.ProfileTabReading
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
 * the first answer replaces them. [refreshError] says why rows that stay could not be read again. [opened] holds the
 * rows as the server opened them for the member, who asked for their words: a mark their author added since the list
 * loaded does not veil them again.
 */
data class ProfilePage<T>(
    val items: List<T> = emptyList(),
    val cursor: String? = null,
    val loading: Boolean = true,
    val error: ApiResult.Error? = null,
    val revealing: Set<Long> = emptySet(),
    val revealErrors: Map<Long, ApiResult.Error> = emptyMap(),
    val opened: Map<Long, T> = emptyMap(),
    val refreshing: Boolean = false,
    val refreshError: ApiResult.Error? = null,
) {
    internal val empty: Boolean get() = items.isEmpty() && cursor == null && (!loading || refreshing) && error == null
}

internal val ProfilePage<*>.reading: ProfileTabReading get() = ProfileTabReading(refreshing, refreshError)

internal typealias ProfileSlice<T> = ListSlice<T, String>

/**
 * A list of a profile, page after page. The cursor of a list of numbered pages is the page to read next, each of
 * [numbered] rows: a row deleted moves the rows after it to other pages.
 */
internal class ProfilePager<T>(
    private val scope: CoroutineScope,
    private val key: (T) -> Long,
    private val numbered: Int? = null,
    private val fetch: suspend (String?) -> ApiResult<ProfileSlice<T>>,
) {
    private val current = MutableStateFlow(ProfilePage<T>())
    val page = current.asStateFlow()
    private var request: Job? = null
    private var rereading: Job? = null
    private var revision = 0L
    private val hidden = mutableSetOf<Long>()
    private val revealed = mutableMapOf<Long, (T, T) -> T>()
    private val changesDuringRead = mutableListOf<(List<T>) -> List<T>>()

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
        if (!first && (current.value.loading || current.value.cursor == null)) return

        if (first) {
            stop()
            revision++
            revealed.clear()
        }

        // The page after waits for the rows read again, which may move its cursor.
        val before = rereading

        current.update { if (first) it.restarted() else it.copy(loading = true, error = null) }
        request = scope.launch {
            before?.join()
            readPage(first)
        }
    }

    private suspend fun readPage(first: Boolean) {
        val cursor = current.value.cursor.takeUnless { first }

        if (!first && cursor == null) return current.update { it.copy(loading = false) }

        val result = fetch(cursor)

        current.update { it.withPage(result, first) }
        changesDuringRead.clear()
    }

    private fun stop() {
        request?.cancel()
        rereading?.cancel()
        changesDuringRead.clear()
    }

    /**
     * Reads again the rows the list shows, with no sign of it, for a return to the list or once a row left it: the
     * list keeps the place of a member far down it and the texts they revealed. A failure leaves the rows as they
     * are and says why; a list that shows none loads as it did the first time.
     */
    fun refresh() {
        val shown = current.value

        if (shown.items.isEmpty() && !shown.empty) return load(first = true)

        stop()
        current.update { it.copy(loading = false, refreshing = false) }
        rereading = scope.launch {
            val rows = shown.items.size.coerceAtMost(READ_AGAIN_ROWS)
            val result = readAgain(key, fetch) { it.size >= rows }

            current.update { it.readAgain(result) }
            changesDuringRead.clear()
        }
    }

    private fun ProfilePage<T>.readAgain(result: ApiResult<ProfileSlice<T>>): ProfilePage<T> = when (result) {
        is ApiResult.Success -> {
            val rows = result.data.over(ListSlice(items, cursor), key) { count -> following(count, numbered) }
            val open = items.filter { key(it) in revealed }.associateBy(key)

            val fresh = rows.items.upToDate().map { row ->
                val id = key(row)

                open[id]?.let { revealed.getValue(id)(row, it) } ?: row
            }

            copy(items = fresh, cursor = rows.cursor, error = null, refreshError = null)
        }
        is ApiResult.Error -> if (result.code in accessDenied) ProfilePage(loading = false, error = result)
            else copy(cursor = following(items.size, numbered), refreshError = result)
    }

    private fun ProfilePage<T>.withPage(result: ApiResult<ProfileSlice<T>>, first: Boolean) = when (result) {
        is ApiResult.Success -> copy(
            items = ((if (first) emptyList() else items) + result.data.items.upToDate()).distinctBy(key),
            cursor = result.data.cursor, loading = false, error = null, refreshing = false,
            refreshError = refreshError.takeUnless { first })
        is ApiResult.Error -> when {
            result.code in accessDenied -> ProfilePage(loading = false, error = result)
            refreshing -> copy(loading = false, refreshing = false, refreshError = result)
            else -> copy(loading = false, error = result)
        }
    }

    /** The rows of the server without those hidden since, and with what changed while they were on their way. */
    private fun List<T>.upToDate(): List<T> =
        changesDuringRead.fold(filterNot { key(it) in hidden }) { rows, change -> change(rows) }

    /** Changes the items loaded, after a write the server confirmed, without loading them again. */
    fun change(transform: (List<T>) -> List<T>) {
        if (request?.isActive == true || rereading?.isActive == true) changesDuringRead += transform

        current.update { it.copy(items = transform(it.items)) }
    }

    /**
     * Opens the row [id] with the answer of [fetchItem]. A row still as the member asked for it takes the answer, which
     * is newer even when the author edited it since; one that changed in between is left to [merge].
     */
    fun reveal(id: Long, merge: (T, T) -> T = { _, open -> open }, fetchItem: suspend () -> ApiResult<T>) {
        if (id in current.value.revealing) return

        val generation = revision
        val asked = current.value.items.find { key(it) == id }
        val open: (T, T) -> T = { row, answer -> if (row == asked) answer else merge(row, answer) }

        current.update { it.copy(revealing = it.revealing + id, revealErrors = it.revealErrors - id) }
        scope.launch {
            val result = fetchItem()

            if (generation != revision) return@launch

            if (result is ApiResult.Success) revealed[id] = merge

            current.update { it.copy(revealing = it.revealing - id).withReveal(id, result, key, open) }
        }
    }
}

/**
 * The cursor after the first [count] rows: numbered pages, each of [numbered] rows, start from the rows left once some
 * were deleted.
 */
private fun ProfilePage<*>.following(count: Int, numbered: Int?): String? =
    if (numbered == null || cursor == null) cursor else (count / numbered).toString()

/** What the list keeps while its first page loads again: its rows, or the placeholder of an empty list. */
private fun <T> ProfilePage<T>.restarted(): ProfilePage<T> {
    val shown = items.isNotEmpty() || empty

    return if (shown) ProfilePage(items, cursor, refreshing = true) else ProfilePage()
}

private fun <T> ProfilePage<T>.withReveal(id: Long, result: ApiResult<T>, key: (T) -> Long,
    merge: (T, T) -> T) = when (result) {
    is ApiResult.Success -> copy(items = items.map { if (key(it) == id) merge(it, result.data) else it },
        opened = opened + (id to result.data))
    is ApiResult.Error -> if (result.code in accessDenied) {
        copy(items = items.filterNot { key(it) == id }, error = result)
    } else copy(revealErrors = revealErrors + (id to result))
}

private val accessDenied = setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE)
