package com.novelrealm.mobile.core.data.library.shelf

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapterlookup.applyFilters
import com.novelrealm.mobile.core.data.chapterlookup.nextUnread
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.preference.library.LibrarySort
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The library on the phone: Mihon's `libraryView` and categories, read once each by the screen that observes them,
 * and the changes a selection makes, each through its interactor, stamped for the sync by the funnel it writes
 * through. [computation] is the dispatcher the library's filters and sorts run on.
 */
class LibraryShelfRepository(
    private val reads: LibraryReads,
    private val edits: LibraryEdits,
    private val sources: ShelfSources,
    val computation: CoroutineDispatcher,
) {

    /**
     * The novels of the library. The novel page writes when it was last closed, a column the library never shows, so
     * a list that differs from the last by that time only is not sent again: the library is not filtered and sorted
     * anew each time a page closes.
     */
    fun favorites(): Flow<List<LibraryNovel>> = reads.getLibraryNovel.subscribe().distinctUntilChanged(::sameShelf)

    /** The downloads of the novels: counted on their covers, deleted with a removal when the member asks. */
    val downloads: ChapterDownloads get() = reads.downloads()

    /** The covers kept of the novels, which a removal deletes as Mihon does; a custom cover stays, kept by the sync. */
    val coverCache: CoverCache get() = edits.coverCache

    fun categories(): Flow<List<Category>> = reads.getCategories.subscribe()

    fun sources(): Flow<Map<Long, ShelfSource>> = sources.subscribe()

    suspend fun setCategories(novelId: Long, categoryIds: List<Long>) {
        edits.setNovelCategories.await(novelId, categoryIds)
    }

    suspend fun setRead(novelIds: Collection<Long>, read: Boolean) {
        novelIds.forEach { edits.setReadStatus.await(it, read) }
    }

    /**
     * Sets when each novel entered the library: null takes it out, as Mihon's removal does, and the time it had puts
     * it back as it was, its categories untouched.
     */
    suspend fun setFavoriteDates(dates: Map<Long, Instant?>) {
        edits.updateNovel.awaitAll(dates.map { (novelId, at) -> NovelUpdate(novelId) { favoriteAt = at } })
    }

    /** The chapter the resume button of the cover of [novel] opens: the one its page resumes with, filters included. */
    suspend fun nextUnreadChapter(novel: Novel): Long? = withContext(computation) {
        val chapters = reads.getNextChapters.await(novel.id)
        val states = downloads.statesOf(novel, chapters)

        chapters.applyFilters(novel, downloads.downloadedOnly.first()) { states[it.id] == Download.State.DOWNLOADED }
            .nextUnread(novel)?.id
    }

    suspend fun chaptersInReadingOrder(novelId: Long): List<Chapter> =
        reads.getNextChapters.await(novelId, onlyUnread = false)

    suspend fun setSort(categoryId: Long?, type: LibrarySort.Type, direction: LibrarySort.Direction) {
        edits.setSortModeForCategory.await(categoryId, type, direction)
    }
}

private fun sameShelf(old: List<LibraryNovel>, new: List<LibraryNovel>): Boolean =
    old == new || old.size == new.size && old.indices.all { index -> old[index].sameOnShelf(new[index]) }

private fun LibraryNovel.sameOnShelf(other: LibraryNovel): Boolean =
    this == other || copy(novel = novel.copy(lastOpenedAt = other.novel.lastOpenedAt)) == other
