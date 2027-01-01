// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaViewModel.kt.
// Modified for Novel Realm: split as the plan's porting limits ask, its fetches, marks, downloads, heart, selection and
// chapter settings in their own classes; the header and the list two flows, each emitting only when it changed; the
// first state read before the route opens, the list held still during the open animation, and the heart drawn before
// its write. A removal and optional deletion of downloads share a confirmation.
package com.novelrealm.mobile.feature.novel.overview

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.ChapterMarkRepository
import com.novelrealm.mobile.core.data.novelpage.NovelEditRepository
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.data.novelpage.NovelRefreshRepository
import com.novelrealm.mobile.core.data.novelpage.NovelSiteFacts
import com.novelrealm.mobile.core.database.driver.SubscriberGate
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.tracedUntilFirst
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.core.ui.link.unlinkedNovelText
import com.novelrealm.mobile.core.ui.opening.RoutePreparation
import com.novelrealm.mobile.core.ui.selection.SelectionSet
import com.novelrealm.mobile.core.ui.siteerror.siteErrorText
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.novel.chapteractions.NovelChapterActions
import com.novelrealm.mobile.feature.novel.chapterfilter.NovelChapterFilters
import com.novelrealm.mobile.feature.novel.chapters.NovelChapterList
import com.novelrealm.mobile.feature.novel.download.NovelDownloadActions
import com.novelrealm.mobile.feature.novel.favorite.FavoriteEvents
import com.novelrealm.mobile.feature.novel.favorite.NovelFavoriteActions
import com.novelrealm.mobile.feature.novel.opening.NovelHead
import com.novelrealm.mobile.feature.novel.opening.NovelOpening
import com.novelrealm.mobile.feature.novel.opening.openedNovel
import com.novelrealm.mobile.feature.novel.opening.rows
import com.novelrealm.mobile.feature.novel.opening.settledWhileOpening
import com.novelrealm.mobile.feature.novel.opening.shownChapterIds
import com.novelrealm.mobile.feature.novel.refresh.NovelRefresh
import com.novelrealm.mobile.feature.novel.refresh.RefreshFailure
import com.novelrealm.mobile.feature.novel.refresh.RefreshTarget
import com.novelrealm.mobile.feature.novel.reviews.NovelReviews
import com.novelrealm.mobile.feature.novel.reviews.ReviewsLink
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/**
 * Mihon's page of a manga for a novel of the phone's database: drawn from its rows as soon as they are read, filled by
 * its site and the server in the background, every mark one local write.
 */
class NovelViewModel(
    saved: SavedStateHandle,
    private val page: NovelPageRepository,
    private val edits: NovelEditRepository,
    marks: ChapterMarkRepository,
    refreshes: NovelRefreshRepository,
    links: AwaitNovelLink,
) : ViewModel() {

    private val route = saved.toRoute<NovelRoute>()
    private val opening = RoutePreparation.take(route) as? NovelOpening
    private val gate = SubscriberGate()
    private val scope = viewModelScope + gate
    private val local = MutableStateFlow(NovelLocal(site = opening?.head?.site,
        reviews = ReviewsLink(askable = refreshes.signedIn)))
    private val selection = MutableStateFlow(SelectionSet<Long>())
    private val chapters = NovelChapterActions(marks, viewModelScope)
    private var promptedToAdd = false
    private val downloads = NovelDownloadActions({ marks.downloads }, viewModelScope, ::offerLibrary)
    private val filters = NovelChapterFilters(marks, viewModelScope)
    private val refresh = NovelRefresh(refreshes, viewModelScope, { page.shownChapterIds(it) }) { notify(it.notice()) }
    private val reviews = NovelReviews(links, viewModelScope, { change ->
        local.update { it.copy(reviews = change(it.reviews)) }
    }) { standing -> notify(NrNotice("reviews-failure", unlinkedNovelText(standing.refused))) }

    private val favorites = NovelFavoriteActions(edits, page, viewModelScope, FavoriteEvents(
        onAskCategories = { show(NovelDialog.Categories(it)) },
        onDuplicates = { show(NovelDialog.Duplicates(it)) },
        onAskRemoval = { show(NovelDialog.Remove(downloads.hasDownloads(it))) },
        onShown = { shown -> local.update { it.copy(favorite = shown) } },
    ))

    private val novel = page.openedNovel(route.novelId, marks).onEach(favorites::follow)
        .shareIn(scope, gate.whileSubscribed(STOP_TIMEOUT), replay = 1)

    private val head = combine(novel, page.link(route.novelId), local) { row, link, state ->
        NovelHead(row, link, state.site)
    }.distinctUntilChanged()

    // The list is read again only when the rows, the novel's chapter settings, the end of its list, the swipes or the
    // downloads change, holds still while the page opens, and grows while the site lists them as their hold tells.
    private val rows = page.rows(novel.distinctUntilChanged { old, new ->
        old.chapterFlags == new.chapterFlags && old.chapterListCompleteAt == new.chapterListCompleteAt
    }, route.novelId, marks.downloads, refresh.state.map { it.hold }.distinctUntilChanged())
        .flowOn(page.worker).distinctUntilChanged()
        .settledWhileOpening(OPEN_SETTLE) { it.list.chapters.isEmpty() }

    val uiState: StateFlow<NovelUiState> = combine(head, rows, selection, refresh.state, local) {
            header, list, selected, fetches, state ->
        stateOf(header, list, PageExtras(selected.ids, fetches, state, route.fromSource))
    }.tracedUntilFirst(TraceSection.NovelFirst) { it.listLoaded }
        .stateIn(scope, gate.whileSubscribed(STOP_TIMEOUT), opening?.let {
            stateOf(it.head, it.rows, PageExtras(local = local.value, fromSource = route.fromSource))
        } ?: NovelUiState(fromSource = route.fromSource))

    init {
        viewModelScope.launch { open() }
    }

    fun onAction(action: NovelAction) {
        val shown = uiState.value
        val row = shown.novel ?: return

        when (action) {
            is NovelAction.LibraryEdit -> onLibraryEdit(action, row)
            NovelAction.AskReviews -> reviews.ask(row.id)
            NovelAction.Left -> reviews.leave()
            NovelAction.Refresh -> viewModelScope.launch { target(row)?.let(refresh::refresh) }
            NovelAction.Retry -> viewModelScope.launch { target(row)?.let(refresh::retry) }
            is NovelAction.SetFetchInterval -> viewModelScope.launch { edits.setFetchInterval(row, action.days) }
            is NovelAction.ShowDialog -> show(action.dialog)
            is NovelAction.NoticeDone -> noticeDone(action, row)
            else -> onChapterAction(action, shown, row)
        }
    }

    private fun onChapterAction(action: NovelAction, shown: NovelUiState, row: Novel) {
        val list = shown.list.chapters
        val selected = list.filter { it.id in shown.selection }
        val states = shown.list.downloadStates

        when (action) {
            is NovelAction.Swipe -> if (action.swipe == ChapterSwipe.Download) {
                downloads.swipe(action.chapter, states[action.chapter.id])
            } else {
                chapters.swipe(action.chapter, action.swipe)
            }
            is NovelAction.DownloadChapter -> downloads.tap(action.chapter, action.tap, states[action.chapter.id])
            is NovelAction.DownloadNext -> downloads.downloadNext(row, shown.list, action.amount, action.custom)
            is NovelAction.ChangeChapters -> filters.change(row, action.change)
            is NovelAction.SetChapterDefaults -> filters.setAsDefault(row, action.applyToLibrary) {
                notify(NrNotice("defaults", UiText.Resource(R.string.novel_chapter_settings_updated_message)))
            }
            NovelAction.ResetChapterSettings -> filters.resetToDefault(row)
            is NovelAction.Select -> selection.update {
                it.toggle(list.map(Chapter::id), action.chapterId, action.selected, action.fromLongPress)
            }
            is NovelAction.SelectAll -> selection.update {
                if (action.select) it.all(list.map(Chapter::id)) else SelectionSet()
            }
            NovelAction.InvertSelection -> selection.update { it.invert(list.map(Chapter::id)) }
            else -> onSelectedAction(action, shown.list, selected, row)
        }
    }

    /** The commands of the selection bar, each of which ends the selection. */
    private fun onSelectedAction(action: NovelAction, list: NovelChapterList, selected: List<Chapter>, row: Novel) {
        when (action) {
            is NovelAction.MarkSelectedRead -> chapters.markRead(selected, action.read)
            is NovelAction.BookmarkSelected -> chapters.bookmark(selected, action.bookmarked)
            NovelAction.MarkPreviousRead -> selected.singleOrNull()
                ?.let { chapters.markPreviousRead(list.chapters, it, row.sortDescending()) }
            NovelAction.DownloadSelected -> downloads.download(row, selected, list)
            is NovelAction.DeleteSelected -> downloads.delete(row, selected.filter { it.id in action.chapterIds })
            else -> return
        }

        selection.value = SelectionSet()
    }

    override fun onCleared() {
        edits.markClosed(route.novelId)
    }

    /** Mihon's first collect: the site resolved, then what the phone lacks fetched, as when a missing site is back. */
    private suspend fun open() {
        val first = novel.first()

        local.value.site?.let { fetchMissing(first, it) }

        page.sites(first).collect { facts ->
            val known = local.value.site

            local.update { it.copy(site = facts) }

            if (known == null || known.site.stub && !facts.site.stub) fetchMissing(novel.first(), facts)
        }
    }

    private suspend fun fetchMissing(row: Novel, facts: NovelSiteFacts) =
        refresh.open(RefreshTarget(row, facts.site, page.link(route.novelId).first()))

    private suspend fun target(row: Novel): RefreshTarget? {
        val site = local.value.site ?: return null

        return RefreshTarget(row, site.site, page.link(route.novelId).first())
    }

    private fun show(dialog: NovelDialog?) = local.update { it.copy(dialog = dialog) }

    private fun onLibraryEdit(action: NovelAction.LibraryEdit, row: Novel) {
        when (action) {
            NovelAction.Favorite -> favorites.tap(row)
            NovelAction.AddDespiteDuplicates -> favorites.add(row, checkDuplicate = false).also { show(null) }
            NovelAction.EditCategories -> favorites.editCategories(row)
            is NovelAction.SetCategories -> favorites.setCategories(row, action.categoryIds).also { show(null) }
            is NovelAction.ConfirmRemoval -> {
                val prompt = local.value.dialog as? NovelDialog.Remove ?: return

                show(null)

                if (row.favorite) favorites.remove(row) {
                    if (prompt.hasDownloads && action.deleteDownloads) downloads.deleteAll(row)
                }
            }
        }
    }

    private fun offerLibrary() {
        if (promptedToAdd || uiState.value.novel?.favorite != false) return

        promptedToAdd = true
        notify(NrNotice(ADD_NOTICE, UiText.Resource(R.string.novel_add_to_library_message),
            UiText.Resource(R.string.novel_add_to_library_label), withDismissAction = true, indefinite = true))
    }

    private fun noticeDone(done: NovelAction.NoticeDone, row: Novel) {
        if (local.value.notices.none { it.id == done.id }) return

        local.update { state -> state.copy(notices = state.notices.filterNot { it.id == done.id }) }

        if (done.id == ADD_NOTICE && done.result == NrNoticeResult.Performed && !row.favorite) favorites.add(row)
    }

    private fun notify(notice: NrNotice) = local.update { it.copy(notices = it.notices + notice) }

    companion object {
        private const val ADD_NOTICE = "add-to-library"
        private val STOP_TIMEOUT = 5.seconds

        /** The open animation, during which the rows drawn are not laid out again. */
        private val OPEN_SETTLE = 300.milliseconds

        val Factory = viewModelFactory {
            initializer {
                val pages = appContainer().novelPages

                NovelViewModel(createSavedStateHandle(), pages.page, pages.edits, pages.marks, pages.refresh,
                    appContainer().communityBooks.links)
            }
        }
    }
}

private fun RefreshFailure.notice() = NrNotice("refresh-failure", when (this) {
    is RefreshFailure.Site -> siteErrorText(cause)
    RefreshFailure.NoChapters -> UiText.Resource(R.string.novel_no_chapters_message)
    RefreshFailure.NoSource -> UiText.Resource(R.string.novel_source_not_installed_description)
})
