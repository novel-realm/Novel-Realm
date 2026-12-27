package com.novelrealm.mobile.feature.novel.page

import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import com.novelrealm.mobile.feature.novel.bars.NovelBarActions
import com.novelrealm.mobile.feature.novel.bars.SelectionBarActions
import com.novelrealm.mobile.feature.novel.chapters.ChapterListEmptyActions
import com.novelrealm.mobile.feature.novel.chapters.ChapterRowActions
import com.novelrealm.mobile.feature.novel.header.NovelActionRowActions
import com.novelrealm.mobile.feature.novel.header.NovelDescriptionActions
import com.novelrealm.mobile.feature.novel.header.NovelInfoActions
import com.novelrealm.mobile.feature.novel.overview.NovelAction
import com.novelrealm.mobile.feature.novel.overview.NovelDialog
import com.novelrealm.mobile.feature.novel.overview.NovelNavigation
import com.novelrealm.mobile.feature.novel.overview.NovelUiState

/** What the page draws and where it leads: the view model's state and actions, and the destinations. */
internal class NovelPageInput(
    val state: NovelUiState,
    val onAction: (NovelAction) -> Unit,
    val navigation: NovelNavigation,
)

/** Every action of the page, each reading the page's latest input when it runs. */
internal class NovelPageActions(
    val bar: NovelBarActions,
    val selection: SelectionBarActions,
    val header: NovelHeaderActions,
    val rows: NovelRowsActions,
)

internal fun novelPageActions(page: () -> NovelPageInput): NovelPageActions {
    val act = { action: NovelAction -> page().onAction(action) }
    val novelId = { page().state.novel?.id }

    return NovelPageActions(
        NovelBarActions(onBack = { page().navigation.onBack() }, onFilter = { act(chapterSettings) },
            onRefresh = { act(NovelAction.Refresh) }, onEditCategories = { act(NovelAction.EditCategories) },
            onMigrate = { novelId()?.let { page().navigation.onMigrate(it) } },
            onEditNotes = { novelId()?.let { page().navigation.onNotes(it) } }),
        SelectionBarActions(onClear = { act(NovelAction.SelectAll(false)) },
            onSelectAll = { act(NovelAction.SelectAll(true)) }, onInvert = { act(NovelAction.InvertSelection) }),
        headerActions(page, act),
        NovelRowsActions(
            ChapterRowActions(onOpen = { page().navigation.onOpenChapter(it.id) },
                onSelect = { chapter, selected, fromLongPress ->
                    act(NovelAction.Select(chapter.id, selected, fromLongPress))
                },
                onSwipe = { chapter, swipe -> act(NovelAction.Swipe(chapter, swipe)) },
                onDownload = { chapter, tap -> act(NovelAction.DownloadChapter(chapter, tap)) }),
            ChapterListEmptyActions(onRetry = { act(NovelAction.Retry) },
                onResetFilters = { act(NovelAction.ChangeChapters(ChapterFlagChange.ClearFilters)) })),
    )
}

private val chapterSettings = NovelAction.ShowDialog(NovelDialog.ChapterSettings)

private fun headerActions(page: () -> NovelPageInput, act: (NovelAction) -> Unit): NovelHeaderActions {
    val navigation = { page().navigation }
    val state = { page().state }

    return NovelHeaderActions(
        NovelInfoActions(onCoverClick = { act(NovelAction.ShowDialog(NovelDialog.Cover)) },
            onSearch = { navigation().onSearch(it) }),
        NovelActionRowActions(onFavorite = { act(NovelAction.Favorite) },
            onEditCategories = { act(NovelAction.EditCategories) },
            onEditInterval = { act(NovelAction.ShowDialog(NovelDialog.FetchInterval)) },
            onReviews = {
                state().figures?.let { navigation().onReviews(it.serverNovelId) } ?: act(NovelAction.AskReviews)
            },
            onWebView = { state().site?.webUrl?.let { navigation().onWebView(it, state().novel?.title) } }),
        NovelDescriptionActions(onGenre = { genre -> state().novel?.let { navigation().onGenre(it.source, genre) } },
            onEditNotes = { state().novel?.let { navigation().onNotes(it.id) } }),
        onChapterSettings = { act(chapterSettings) },
    )
}
