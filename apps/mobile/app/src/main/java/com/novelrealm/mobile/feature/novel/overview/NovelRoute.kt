package com.novelrealm.mobile.feature.novel.overview

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.ChapterMarkRepository
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.RoutePreparer
import com.novelrealm.mobile.core.ui.opening.TracedRoute
import com.novelrealm.mobile.feature.novel.opening.prepareNovelOpening
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.serialization.Serializable

/** The page of the novel [novelId] of the phone's database; [fromSource] tells it was opened from a source. */
@Serializable
data class NovelRoute(val novelId: Long, val fromSource: Boolean) : NavKey, TracedRoute {
    override val opening: Opening get() = Opening.Novel

    companion object {
        /** Reads the header and the rows of a novel's page on [scope] as its route is pushed, from [page]. */
        fun preparer(scope: CoroutineScope, page: () -> NovelPageRepository, marks: () -> ChapterMarkRepository) =
            RoutePreparer { route ->
                (route as? NovelRoute)?.let { novel ->
                    scope.async { prepareNovelOpening(novel.novelId, page(), marks()) }
                }
            }
    }
}

/**
 * Where the page of a novel leads: back, a chapter, a genre searched in the novel's source, a title or an author
 * searched in every source, the novel's site, the community's reviews of [onReviews]'s server novel, the migration, the
 * migration of a duplicate to this novel, the notes, the categories, and another novel of the library.
 */
data class NovelNavigation(
    val onBack: () -> Unit,
    val onOpenChapter: (chapterId: Long) -> Unit = {},
    val onGenre: (sourceId: Long, genre: String) -> Unit = { _, _ -> },
    val onSearch: (query: String) -> Unit = {},
    val onWebView: (url: String, novel: Novel?) -> Unit = { _, _ -> },
    val onReviews: (serverNovelId: Long) -> Unit = {},
    val onMigrate: (novelId: Long) -> Unit = {},
    val onMigrateDuplicate: (fromNovelId: Long, toNovelId: Long) -> Unit = { _, _ -> },
    val onNotes: (novelId: Long) -> Unit = {},
    val onEditCategories: () -> Unit = {},
    val onOpenNovel: (novelId: Long) -> Unit = {},
)
