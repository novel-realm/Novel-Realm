package com.novelrealm.mobile.core.data.passage

/**
 * What the quote collection is narrowed to. A blank [query] and an empty [novelIds] set are left out of the request.
 * [sort] is [SORT_RECENT] or [SORT_OLDEST], and [days] keeps the quotes
 * of the last days, [ALL_TIME] keeping them all: both are always sent.
 */
data class QuoteFilter(
    val novelId: Long? = null,
    val query: String? = null,
    val sort: String = SORT_RECENT,
    val days: Int = ALL_TIME,
    val novelIds: Set<Long> = emptySet(),
) {

    companion object {
        const val SORT_RECENT = "recent"
        const val SORT_OLDEST = "oldest"
        const val ALL_TIME = 0
    }
}
