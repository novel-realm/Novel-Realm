package com.novelrealm.mobile.feature.explore.sourcebrowse

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.feature.explore.favorite.FavoriteQuestion
import com.novelrealm.mobile.feature.explore.novelgrid.BrowseLayout

sealed interface BrowseSourceAction {

    /** The Popular or the Latest chip, which resets the filters as in Mihon. */
    data class SelectListing(val latest: Boolean) : BrowseSourceAction

    /** The text of the search bar, null once it closes. */
    data class ChangeQuery(val query: String?) : BrowseSourceAction

    data class Search(val query: String) : BrowseSourceAction

    /** Adds the extension [key], which gives the missing source: the browse then opens as it was asked. */
    data class AddExtension(val key: String) : BrowseSourceAction

    data class ShowFilters(val shown: Boolean) : BrowseSourceAction

    /** The filter sheet edited a filter of [filters] in place. */
    data class UpdateFilters(val filters: FilterList) : BrowseSourceAction

    data object ResetFilters : BrowseSourceAction

    data object ApplyFilters : BrowseSourceAction

    data class SetLayout(val layout: BrowseLayout) : BrowseSourceAction

    /** Back on the screen: the covers per row may have changed in the settings of the library. */
    data object ReadColumns : BrowseSourceAction

    /** Mihon's long press of a cover: [novel], as its row is now, joins the library or leaves it. */
    data class Hold(val novel: Novel) : BrowseSourceAction

    data class AddDuplicate(val question: FavoriteQuestion.Duplicates) : BrowseSourceAction

    data class ChooseCategories(val question: FavoriteQuestion.Categories, val categoryIds: List<Long>) :
        BrowseSourceAction

    data object DismissDialog : BrowseSourceAction

    data object ConfirmRemoval : BrowseSourceAction
}
