package com.novelrealm.mobile.core.data.paging

import com.novelrealm.mobile.core.network.ApiResult

/**
 * How many rows of a list are read again at most: what a return costs the server stops growing with how far the member
 * went. The rows under them stay as they were.
 */
const val READ_AGAIN_ROWS = 60

/** The rows of a list and the cursor of the page after them, null at the end of the list. */
data class ListSlice<T, C : Any>(val items: List<T>, val cursor: C?)

/**
 * Reads again, page after page from the first, the rows a list already shows, so that it keeps the place of a member
 * far down it: until [reached] holds of the rows read, or the list ends. A row two pages repeat, because one came in
 * above it meanwhile, is kept once, by its [key]. A page that fails ends the reading there: what was read before it is
 * still the newest, and is kept when it [joins] the rows shown, else the failure stands.
 */
suspend fun <T, C : Any> readAgain(key: (T) -> Any, fetch: suspend (C?) -> ApiResult<ListSlice<T, C>>,
    joins: (List<T>) -> Boolean = { true }, reached: (List<T>) -> Boolean): ApiResult<ListSlice<T, C>> {
    var read = ListSlice<T, C>(emptyList(), null)

    do {
        val page = when (val result = fetch(read.cursor)) {
            is ApiResult.Error ->
                return if (read.cursor == null || !joins(read.items)) result else ApiResult.Success(read)
            is ApiResult.Success -> result.data
        }

        read = ListSlice((read.items + page.items).distinctBy(key), page.cursor)
    } while (read.cursor != null && !reached(read.items))

    return ApiResult.Success(read)
}

/**
 * The rows read again followed by those [shown] under them, which [next] says how to go on from, given their count:
 * the cursor they had, unless the pages are numbered, where a row removed shifts the ones after it.
 */
fun <T, C : Any> ListSlice<T, C>.over(shown: ListSlice<T, C>, key: (T) -> Any,
    next: (Int) -> C? = { shown.cursor }): ListSlice<T, C> {
    val last = items.lastOrNull()?.let(key)
    val under = shown.items.dropWhile { key(it) != last }.drop(1)

    if (cursor == null || under.isEmpty()) return this

    val rows = (items + under).distinctBy(key)

    return ListSlice(rows, next(rows.size))
}
