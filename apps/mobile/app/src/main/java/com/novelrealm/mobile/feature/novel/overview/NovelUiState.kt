package com.novelrealm.mobile.feature.novel.overview

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.link.NovelLink
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.NovelSiteFacts
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.core.ui.category.DuplicateNovelCard
import com.novelrealm.mobile.feature.novel.chapters.ChapterSwipes
import com.novelrealm.mobile.feature.novel.chapters.NovelChapterList
import com.novelrealm.mobile.feature.novel.favorite.shownInLibrary
import com.novelrealm.mobile.feature.novel.header.NovelFiguresLine
import com.novelrealm.mobile.feature.novel.header.NovelSiteLine
import com.novelrealm.mobile.feature.novel.opening.NovelHead
import com.novelrealm.mobile.feature.novel.opening.NovelRows
import com.novelrealm.mobile.feature.novel.refresh.RefreshStatus
import com.novelrealm.mobile.feature.novel.reviews.ReviewsLink

/**
 * The page of a novel: its row, null until the database answers; its site and the community's figures; its chapter
 * [list], [listLoaded] once the rows were read; the [selection], the site's fetches, the dialog and notices open, and
 * whether it was opened [fromSource], which opens its description expanded as Mihon's.
 */
@Immutable
data class NovelUiState(
    val novel: Novel? = null,
    val site: NovelSiteLine? = null,
    val figures: NovelFiguresLine? = null,
    val list: NovelChapterList = NovelChapterList.EMPTY,
    val listLoaded: Boolean = false,
    val swipes: ChapterSwipes = ChapterSwipes(ChapterSwipe.Disabled, ChapterSwipe.Disabled),
    val selection: Set<Long> = emptySet(),
    val refresh: RefreshStatus = RefreshStatus(),
    val dialog: NovelDialog? = null,
    val notices: List<NrNotice> = emptyList(),
    val fromSource: Boolean = false,
    val reviews: ReviewsLink = ReviewsLink(),
)

/** The dialog over the page, one at a time as in Mihon. */
@Immutable
sealed interface NovelDialog {
    data class Remove(val hasDownloads: Boolean) : NovelDialog

    data object ChapterSettings : NovelDialog
    data object FetchInterval : NovelDialog
    data object Cover : NovelDialog
    data class Categories(val choices: List<CheckboxChoice<CategoryOption>>) : NovelDialog
    data class Duplicates(val duplicates: List<DuplicateNovelCard>) : NovelDialog
}

/**
 * The page's own state beside the rows: the site once resolved, the dialog, the notices, the heart as the member just
 * set it until the row says so, and the reviews of a novel the server does not know yet.
 */
internal data class NovelLocal(
    val site: NovelSiteFacts? = null,
    val dialog: NovelDialog? = null,
    val notices: List<NrNotice> = emptyList(),
    val favorite: Boolean? = null,
    val reviews: ReviewsLink = ReviewsLink(),
)

/**
 * What the page shows beside its header and rows: the selection, the site's fetches, its own state, and whether it was
 * opened from a source.
 */
internal class PageExtras(
    val selection: Set<Long> = emptySet(),
    val refresh: RefreshStatus = RefreshStatus(),
    val local: NovelLocal = NovelLocal(),
    val fromSource: Boolean = false,
)

internal fun stateOf(head: NovelHead, rows: NovelRows, extras: PageExtras): NovelUiState {
    val state = extras.local
    val novel = state.favorite?.let(head.novel::shownInLibrary) ?: head.novel

    return NovelUiState(novel, head.site?.line(novel), head.link?.figuresLine(), rows.list, listLoaded = true,
        rows.swipes, extras.selection, extras.refresh, state.dialog, state.notices, extras.fromSource, state.reviews)
}

private fun NovelSiteFacts.line(novel: Novel) =
    NovelSiteLine(novel.source, site.name, site.stub, webUrl)

private fun NovelLink.figuresLine(): NovelFiguresLine? {
    val serverId = serverNovelId ?: return null

    return NovelFiguresLine(serverId, figures?.rating, figures?.ratingCount)
}
