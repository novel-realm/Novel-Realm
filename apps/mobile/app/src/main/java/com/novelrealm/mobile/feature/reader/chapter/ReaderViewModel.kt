// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt.
// Modified for Novel Realm: the state and the events of Mihon's reader view model, its loading, writes, downloads,
// community and followed position split into the classes of feature/reader/session; a chapter of text read as a list
// of paragraphs, its position the paragraph at the top and its share; a position another device wrote applied while
// the member has not moved the page; the community of the chapter switched on once the server knows it.
package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapteractivity.land
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.chaptertext.ReaderRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.tracedUntilFirst
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsEditor
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.session.ChapterCommunity
import com.novelrealm.mobile.feature.reader.session.ReaderChapter
import com.novelrealm.mobile.feature.reader.session.ReaderChapterLoader
import com.novelrealm.mobile.feature.reader.session.ReaderCommunityGate
import com.novelrealm.mobile.feature.reader.session.ReaderDownloadHooks
import com.novelrealm.mobile.feature.reader.session.ReaderPositionTracker
import com.novelrealm.mobile.feature.reader.session.ReaderProgressWriter
import com.novelrealm.mobile.feature.reader.session.ViewerChapters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The share of the text read past which the next chapter is prepared, and those after it downloaded, as Mihon's. */
private const val AHEAD_PERCENT = 25
private const val FINISHED_PERCENT = 100
private val EMPTY_TITLE = R.string.reader_phase_empty_title

/**
 * The chapter being read and its neighbours, from the phone's database. The text never waits for anything but itself:
 * the chapter's row and its novel are read, then the text from the memory, the download, the cache or the site, while
 * the list of the novel's chapters is read beside it for the neighbours, and completed after it when the phone holds
 * only some of them. The community of the chapter follows once the
 * server knows the chapter.
 */
class ReaderViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val readerRepository: ReaderRepository,
    private val readerProgressRepository: ReaderProgressRepository,
    readerPreferences: ReaderPreferences,
    sessionStore: SessionStore,
    private val anchorRepository: AnchorRepository,
) : ViewModel() {

    private val editor = ReaderSettingsEditor(readerPreferences)
    private val route = savedStateHandle.toRoute<ReaderRoute>()
    private val reading = MutableStateFlow(ReaderUiState(route = route, preferences = readerPreferences.settings(),
        askedQuoteId = route.quoteId.takeUnless { savedStateHandle.passageOpened }))

    val uiState: StateFlow<ReaderUiState> = combine(reading, editor.changes) { state, (settings, resetId) ->
        state.copy(preferences = settings, resetId = resetId)
    }.tracedUntilFirst(TraceSection.ReaderFirst) { !it.isLoading }
        .stateIn(viewModelScope, SharingStarted.Eagerly, reading.value)

    private val loader = ReaderChapterLoader(readerRepository, viewModelScope)
    private val progress = ReaderProgressWriter(readerProgressRepository, viewModelScope)
    private val downloads = ReaderDownloadHooks(readerProgressRepository, viewModelScope)
    private val position = ReaderPositionTracker()

    private val gate = ReaderCommunityGate(readerRepository, sessionStore.isAuthenticated)

    private var opened: ReaderChapter? = null
    private var viewer: ViewerChapters? = null
    private var load: Job? = null
    private var watch: Job? = null
    private var requested = savedStateHandle.readingChapter()
    private var finished: Long? = null
    private var preparedFor: Long? = null
    private var noticeId = 0L
    private var pulledId = 0L

    init {
        loadChapter(requested)
    }

    fun onAction(action: ReaderAction) {
        when (action) {
            ReaderAction.OpenPrevious, ReaderAction.OpenNext ->
                reading.value.neighbour(action)?.let { loadChapter(it.id) }
            ReaderAction.Retry -> if (!reading.value.isLoading) loadChapter(requested)
            is ReaderAction.Read -> read(action)
            ReaderAction.Finish -> finish(position.last)
            ReaderAction.Paused -> pause()
            is ReaderAction.ReadTime -> progress.readTime(action)
            ReaderAction.ToggleFavorite -> toggleBookmark()
            ReaderAction.ThreadOpened, ReaderAction.QuoteOpened -> {
                savedStateHandle.passageOpened = true
                reading.update { it.copy(thread = null, askedQuoteId = null) }
            }

            is ReaderAction.Heard -> reading.update { it.heard(action, ++noticeId) }
            ReaderAction.RetryCommunity -> viewModelScope.launch { gate.retry(opened) }
            is ReaderAction.UpdatePreferences -> editor.update(action.transform)
            ReaderAction.ResetPreferences -> editor.reset()
            is ReaderAction.UndoReset -> editor.resolve(action.id, undo = true)
            else -> Unit
        }
    }

    override fun onCleared() {
        pause()
        downloads.onClosed()

        if (!readerProgressRepository.incognito) downloads.deletePending()
    }

    private fun loadChapter(chapterId: Long) {
        // Mihon's change of chapter: what the chapter left waits to write is written, and a new reading time starts.
        if (opened != null) {
            pause()
            progress.restartReadTimer()
        }

        load?.cancel()
        requested = chapterId
        reading.update { it.loading() }

        load = viewModelScope.launch {
            val chapter = loader.chapter(chapterId)
                ?: return@launch reading.update { it.failed(ReaderFailure(UiText.Resource(EMPTY_TITLE))) }

            val placed = { found: ViewerChapters ->
                viewer = found
                reading.update { if (it.chapter?.id == found.currChapter.id) it.copy(viewer = found) else it }
            }

            val listed = launch { placed(loader.viewerChapters(chapter)) }

            val request = loader.request(chapter)

            when (val text = loader.peek(request)?.let { ApiResult.Success(it) } ?: loader.load(request)) {
                is ApiResult.Success -> showChapter(chapter.copy(pageUrl = readerRepository.chapterUrl(request)),
                    text.data)
                is ApiResult.Error -> reading.update { it.failed(text.toReaderFailure()) }
            }

            listed.join()
            loader.completedChapters(chapter)?.let(placed)
        }
    }

    private fun showChapter(opened: ReaderChapter, content: String) {
        val chapter = opened.chapter
        // Mihon opens a chapter read from its start, and another where the member left it.
        val opening = if (chapter.read) ChapterPosition.START else chapter.position

        loader.shape(chapter.id, content, opening.block.toInt())

        if (!readerProgressRepository.incognito) {
            progress.keepBlockCount(chapter, content)
            downloads.onChapterOpened(chapter.id)
        }

        savedStateHandle.showReading(chapter.id)
        this.opened = opened
        position.opened(chapter.position)
        preparedFor = null
        reading.update { it.shown(opened, content, opening, viewer) }

        // The chapter left is followed until this one takes its place: a neighbour that fails leaves it on the page.
        watch?.cancel()
        watch = viewModelScope.launch {
            val scope = this

            launch { readerRepository.subscribePosition(chapter.id).collect(::pulled) }
            gate.observe(chapter.id, chapter.novelId).collect { community(scope, it) }
        }
    }

    /** A position written for the chapter on the page, by another device: applied while the member has not moved. */
    private fun pulled(pulled: ChapterPosition?) {
        if (pulled != null && position.pull(pulled, reading.value.isRead)) {
            reading.update { it.copy(pulled = PulledPosition(++pulledId, pulled)) }
        }
    }

    /**
     * The community of the chapter shown. Its paragraphs are hashed before it is ready: its marks, its threads and
     * what the member writes there go by the hashes. Only the passage of the route waits for the server.
     */
    private suspend fun community(scope: CoroutineScope, community: ChapterCommunity) {
        val chapter = reading.value.chapter ?: return
        val serverId = community.link.serverChapterId?.takeIf { community.community == Community.READY }
        val anchors = serverId?.let { anchorRepository.anchorsOf(it, chapter.content) }

        reading.update { it.copy(community = community, anchors = anchors ?: it.anchors) }

        if (anchors == null || preparedFor == serverId) return

        preparedFor = serverId

        if (chapter.id == route.chapterId && route.block != null) scope.launch { locate(anchors) }
    }

    /** Places the passage of the route by the [anchors] of its chapter, then asks for its thread, if it names one. */
    private suspend fun locate(anchors: ChapterAnchors) {
        val landing = route.passageTarget(anchorRepository)?.let(anchors::land)
        val thread = route.threadAt(landing).takeUnless { savedStateHandle.passageOpened }

        reading.update { it.located(landing, thread, ++noticeId) }
    }

    private fun read(action: ReaderAction.Read) {
        val opened = opened?.takeIf { it.chapter.id == action.chapterId } ?: return
        val finishing = action.percent >= FINISHED_PERCENT

        // The page moving itself to a position another device wrote is not the member moving it.
        if (!position.settled(action.position, finishing)) return

        reading.update { it.copy(failure = null) }

        val next = reading.value.nextChapter?.takeIf { action.percent > AHEAD_PERCENT }

        // Private reading keeps no trace of what is read, and the next chapter prepared is not one.
        if (!readerProgressRepository.incognito) {
            if (finishing) finish(action.position)
            else progress.savePosition(opened.chapter.id, action.position)

            next?.let { downloads.downloadNextChapters(opened.novel, opened.chapter, it) }
        }

        next?.let { loader.preload(opened.novel, it) }
    }

    /** Mihon's progress on complete: the chapter finished, its duplicates read, the download behind it deleted. */
    private fun finish(position: ChapterPosition) {
        val opened = opened?.takeIf { it.chapter.id != finished } ?: return
        val chapter = opened.chapter

        finished = chapter.id
        reading.update { if (it.chapter?.id == chapter.id) it.copy(isRead = true) else it }

        // Keep the end card navigable after an explicit finish without writing anything in private mode.
        if (readerProgressRepository.incognito) return

        progress.finish(chapter, position, loader.chapters)
        loader.markRead(chapter.id)
        downloads.deleteChapterIfNeeded(opened.novel, chapter, loader.chapters)
    }

    private fun toggleBookmark() {
        val chapter = opened?.chapter ?: return
        val bookmarked = !reading.value.isBookmarked

        reading.update { it.copy(isBookmarked = bookmarked) }
        progress.setBookmark(chapter.id, bookmarked)
    }

    /** The reader leaves the screen: the position waiting is written, and the time read added to the history. */
    private fun pause() {
        progress.flushPosition()
        opened?.let { progress.flushReadTimer(it.chapter.id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                val reader = container.reader

                container.prepareReader()
                ReaderViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    readerRepository = reader.readerRepository,
                    readerProgressRepository = reader.progressRepository,
                    readerPreferences = container.readerPreferences,
                    sessionStore = container.sessionStore,
                    anchorRepository = container.anchorRepository,
                )
            }
        }
    }
}
