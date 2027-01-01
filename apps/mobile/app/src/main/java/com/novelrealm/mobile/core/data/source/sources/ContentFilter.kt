package com.novelrealm.mobile.core.data.source.sources

import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The content the member allows, by rating, as Mihon's content warnings: the lists never offer an extension of a
 * [hidden] rating, and one already installed gives its sources all the same unless the choice [appliesToInstalled].
 */
data class ContentFilter(private val hidden: Set<ContentRating>, private val appliesToInstalled: Boolean) {

    /** Whether the lists offer an extension of this [rating] to add. */
    fun offers(rating: ContentRating): Boolean = rating !in hidden

    /** Whether an extension of this [rating] gives its sources once installed; null when nothing rates it. */
    fun loads(rating: ContentRating?): Boolean = !appliesToInstalled || rating !in hidden
}

/** The name of a rating, the same where the member allows it and where an extension carries it. */
@get:StringRes
val ContentRating.label: Int
    get() = when (this) {
        ContentRating.SAFE -> R.string.explore_rating_safe_label
        ContentRating.MIXED -> R.string.explore_rating_mixed_label
        ContentRating.ADULT -> R.string.explore_rating_adult_label
    }

/** The filter as the member left it. */
fun SourcePreferences.contentFilter(): ContentFilter =
    ContentFilter(hiddenRatings.get(), applyRatingsToInstalled.get())

/** The filter, again at each change of what it holds. */
fun SourcePreferences.contentFilters(): Flow<ContentFilter> =
    combine(hiddenRatings.changes(), applyRatingsToInstalled.changes(), ::ContentFilter)
