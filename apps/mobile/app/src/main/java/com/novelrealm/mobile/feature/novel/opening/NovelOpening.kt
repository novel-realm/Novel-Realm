package com.novelrealm.mobile.feature.novel.opening

import com.novelrealm.mobile.core.data.chapterlookup.applyFilters
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.link.NovelLink
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelpage.ChapterMarkRepository
import com.novelrealm.mobile.core.data.novelpage.NovelPageRepository
import com.novelrealm.mobile.core.data.novelpage.NovelSiteFacts
import com.novelrealm.mobile.feature.novel.chapters.ChapterDownloadView
import com.novelrealm.mobile.feature.novel.chapters.ChapterSwipes
import com.novelrealm.mobile.feature.novel.chapters.NovelChapterList
import com.novelrealm.mobile.feature.novel.chapters.chapterListOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How long the opening waits for the novel's site, which the index may still be loading at a cold start. */
private val SITE_WAIT = 40.milliseconds

/** The header of the page: the novel's row, its link and its site. */
internal data class NovelHead(val novel: Novel, val link: NovelLink?, val site: NovelSiteFacts?)

/** The chapter list as drawn, and the swipes of its rows. */
internal data class NovelRows(val list: NovelChapterList, val swipes: ChapterSwipes)

/** What the page of a novel draws first, read before its route opens: its header and its rows. */
internal data class NovelOpening(val head: NovelHead, val rows: NovelRows)

/**
 * The row of [novelId], given first the default chapter settings when it is outside the library, as Mihon's screen
 * does on opening: written before the row is read, so that the list is drawn once with them rather than twice.
 */
internal fun NovelPageRepository.openedNovel(novelId: Long, marks: ChapterMarkRepository): Flow<Novel> = flow {
    marks.applyDefaultsIfNeeded(novel(novelId).first())
    emitAll(novel(novelId))
}

/**
 * The list of [novel]'s chapters as drawn, read once its rows, its settings, its swipes or its [downloads] changed. A
 * chapter the site removed is in it while it is downloaded.
 * While the site lists them, [hold] tells which rows are drawn: see [ListingHold].
 *
 * A novel opened outside the library has no chapter to start with until its list is complete, as on Mihon's page: the
 * site gives the newest chapters first, and the oldest of those received so far is not the first of the novel. One
 * added to the library meanwhile still waits, while one opened from the library starts at once.
 */
internal fun NovelPageRepository.rows(novel: Flow<Novel>, novelId: Long, downloads: ChapterDownloads,
    hold: Flow<ListingHold> = flowOf(ListingHold.None)): Flow<NovelRows> = flow {
    val growth = ListGrowth()
    val inLibrary = novel.first().favorite
    val listed = combine(chapters(novelId), hold) { rows, mode -> rows to mode }

    emitAll(combine(novel, listed, look(), downloads.downloadedOnly, downloads.changes) {
            row, (chapterRows, mode), look, downloadedOnly, _ ->
        val states = ChapterDownloadView(downloadedOnly, downloads.statesOf(row, chapterRows))
        val kept = chapterRows.filter {
            it.removedAt == null || states.states[it.id] == Download.State.DOWNLOADED
        }

        val shown = growth.shown(mode, kept) { all ->
            all.applyFilters(row, downloadedOnly) { states.states[it.id] == Download.State.DOWNLOADED }
        }

        val list = chapterListOf(row, shown, look.hideMissing, states)
        val startable = inLibrary || row.chapterListCompleteAt != null

        NovelRows(if (startable) list else list.copy(next = null), ChapterSwipes(look.swipeEnd, look.swipeStart))
    })
}

/** The ids of [novelId]'s chapters in the database now: those a refresh that begins holds on the page. */
internal suspend fun NovelPageRepository.shownChapterIds(novelId: Long): Set<Long> =
    chapters(novelId).first().mapTo(HashSet()) { it.id }

/**
 * Reads the page of [novelId] as its view model's first state draws it, off the main thread, so that the route can
 * open on a frame that already holds the header and the rows. The site is waited for only a moment.
 */
internal suspend fun prepareNovelOpening(novelId: Long, page: NovelPageRepository,
    marks: ChapterMarkRepository): NovelOpening = coroutineScope {
    val novel = page.openedNovel(novelId, marks).first()
    val link = async { page.link(novelId).first() }
    val site = async { withTimeoutOrNull(SITE_WAIT) { page.site(novel) } }
    val rows = withContext(page.worker) { page.rows(flowOf(novel), novelId, marks.downloads).first() }

    NovelOpening(NovelHead(novel, link.await(), site.await()), rows)
}

/**
 * The list while the page opens: a list that appears passes at once, a change of a list already drawn waits for the
 * end of [window], so that the rows are not laid out again page by page during the open animation; then every change
 * passes. [empty] tells a list that shows no rows yet.
 */
internal fun <T> Flow<T>.settledWhileOpening(window: Duration, empty: (T) -> Boolean): Flow<T> = flow {
    coroutineScope {
        val values = this@settledWhileOpening.conflate().produceIn(this)
        val opening = Opening<T>(empty)
        val opened = launch { delay(window) }

        // Only the wait for a list ends with the window: a list being drawn as it ends is drawn to its end.
        while (true) {
            val next = select<Held<T>?> {
                opened.onJoin { null }
                values.onReceiveCatching { list -> list.takeIf { it.isSuccess }?.let { Held(it.getOrThrow()) } }
            } ?: break

            opening.take(next.value)?.let { emit(it.value) }
        }

        opened.cancel()
        opening.held?.let { emit(it.value) }

        for (value in values) emit(value)
    }
}

/** The lists of the opening: those that show rows once one did are held, the latest one kept. */
private class Opening<T>(private val empty: (T) -> Boolean) {
    private var drawnEmpty = true

    var held: Held<T>? = null
        private set

    /** The list to draw now, or null when it waits for the end of the opening. */
    fun take(value: T): Held<T>? {
        if (!drawnEmpty) {
            held = Held(value)

            return null
        }

        drawnEmpty = empty(value)

        return Held(value)
    }
}

private class Held<T>(val value: T)
