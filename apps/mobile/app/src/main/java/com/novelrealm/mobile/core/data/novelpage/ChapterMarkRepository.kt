package com.novelrealm.mobile.core.data.novelpage

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.ChapterFlags
import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.preference.library.LibraryPreferences

/**
 * The marks of a novel's chapters and the settings of its list, each one local write: a batch of read marks is one
 * UPDATE, and a setting one write of the novel's row. [listing] holds the downloads of the chapters.
 */
class ChapterMarkRepository internal constructor(
    private val interactors: NovelInteractors,
    private val library: LibraryPreferences,
    private val listing: () -> ChapterDownloads,
) {

    /** Where the chapters stand in the downloads, and the downloads the page asks for. */
    val downloads: ChapterDownloads get() = listing()

    /** Queues the [chapters] of [novel] not downloaded yet, as Mihon's download of a selection or a swipe. */
    suspend fun download(novel: Novel, chapters: List<Chapter>) = downloads.download(novel, chapters)

    suspend fun setRead(chapters: List<Chapter>, read: Boolean) {
        interactors.setReadStatus.await(read, chapters)
    }

    /** Bookmarks [chapters], or takes their bookmark off, skipping those already so. */
    suspend fun setBookmark(chapters: List<Chapter>, bookmarked: Boolean) {
        val changed = chapters.filterNot { it.bookmark == bookmarked }

        if (changed.isNotEmpty()) interactors.updateChapter.awaitAll(changed.map { ChapterUpdate(it.id) {
            bookmark = bookmarked
        } })
    }

    suspend fun setFlag(novel: Novel, change: ChapterFlagChange) {
        interactors.setNovelChapterFlags.await(novel, change)
    }

    /** Gives a novel outside the library the default settings, as Mihon does on opening its screen. */
    suspend fun applyDefaultsIfNeeded(novel: Novel) {
        if (novel.favorite || novel.chapterFlags == defaults().toLong()) return

        interactors.setNovelDefaultChapterFlags.await(novel)
    }

    suspend fun resetToDefault(novel: Novel) = interactors.setNovelDefaultChapterFlags.await(novel)

    /** Mihon's "set as default": [novel]'s settings become those of new novels, and of the library if asked. */
    suspend fun saveAsDefault(novel: Novel, applyToLibrary: Boolean) {
        with(library) {
            filterChapterByRead.set(novel.chapterFlags and ChapterSettings.CHAPTER_UNREAD_MASK)
            filterChapterByDownloaded.set(novel.chapterFlags and ChapterSettings.CHAPTER_DOWNLOADED_MASK)
            filterChapterByBookmarked.set(novel.chapterFlags and ChapterSettings.CHAPTER_BOOKMARKED_MASK)
            sortChapterBySourceOrNumber.set(novel.sorting)
            displayChapterByNameOrNumber.set(novel.displayMode)
            sortChapterByAscendingOrDescending.set(novel.chapterFlags and ChapterSettings.CHAPTER_SORT_DIR_MASK)
        }

        if (applyToLibrary) interactors.setNovelDefaultChapterFlags.awaitAll()
    }

    private fun defaults() = with(library) {
        ChapterFlags(
            unreadFilter = filterChapterByRead.get(),
            downloadedFilter = filterChapterByDownloaded.get(),
            bookmarkedFilter = filterChapterByBookmarked.get(),
            sortingMode = sortChapterBySourceOrNumber.get(),
            sortingDirection = sortChapterByAscendingOrDescending.get(),
            displayMode = displayChapterByNameOrNumber.get(),
        )
    }
}
