package com.novelrealm.mobile.feature.explore.migratesearch

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchAction

sealed interface MigrateSearchAction {

    /** An action of the bar of the global search: the query, the search, the sources with results only. */
    data class Search(val action: GlobalSearchAction) : MigrateSearchAction

    /** The novel picked as the match of the migration list under the search. */
    data class Pick(val novel: Novel) : MigrateSearchAction
}
