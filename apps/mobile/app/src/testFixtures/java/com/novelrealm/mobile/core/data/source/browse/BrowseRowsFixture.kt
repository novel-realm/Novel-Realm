package com.novelrealm.mobile.core.data.source.browse

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapterSummaryByNovelId
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncOptions
import com.novelrealm.mobile.core.data.chaptersync.SyncChaptersWithSource
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.library.favorite.GetDuplicateLibraryNovel
import com.novelrealm.mobile.core.data.library.favorite.GetFavorites
import com.novelrealm.mobile.core.data.library.favorite.LibraryFollowUps
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.migration.search.CandidateRows
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelchange.SetNovelChapterFlags
import com.novelrealm.mobile.core.data.novelchange.SetNovelDefaultChapterFlags
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelFromRemote
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novellookup.NetworkToLocalNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import java.io.File
import kotlin.time.Duration

/**
 * Mihon's interactors of Explorer on the database of [fixture], as the app's container builds them, with the covers
 * of the library under [coverFolder].
 */
class BrowseRowsFixture(val fixture: DatabaseFixture, coverFolder: File) {

    val preferences = LibraryPreferences(InMemoryPreferenceStore())
    val novels = NovelRepository(fixture.handler)
    val library = LibraryRepository(fixture.handler)
    val sources = SourceRepository(fixture.handler)
    val coverCache = CoverCache { coverFolder }

    /** The novels whose server ids were asked for. */
    val linkRequests = mutableListOf<Long>()
    private val chapters = ChapterRepository(fixture.handler)
    private val categories = CategoryRepository(fixture.handler)
    private val novelCategories = NovelCategoryRepository(fixture.handler)
    private val updateNovel = UpdateNovel(novels, FetchInterval(GetChaptersByNovelId(chapters)))
    private val getCategories = GetCategories(categories, novelCategories)
    private val networkToLocalNovel = NetworkToLocalNovel(novels, sources)

    val browsed = BrowsedRows(networkToLocalNovel, GetNovel(novels), sources, GetFavorites(library))

    val favorites = FavoriteRows(
        ToggleFavorite(updateNovel, GetDuplicateLibraryNovel(library), getCategories,
            SetNovelCategories(novelCategories), preferences, LibraryFollowUps(coverCache) { linkRequests += it }),
        getCategories,
        SetNovelDefaultChapterFlags(preferences, SetNovelChapterFlags(novels), library),
        sources,
        coverCache,
        GetNovel(novels),
    )

    val updateNovelFromRemote = UpdateNovelFromRemote(novels, SyncChaptersWithSource(novels,
        ChapterListRepository(fixture.handler), updateNovel, NovelWriteLocks(),
        ChapterSyncOptions(preferences, Duration.ZERO)), preferences, coverCache)

    /** What the matches of a migration are stored and read with, [siteOf] telling the site of a row. */
    fun candidates(siteOf: suspend (Novel) -> NovelSite) =
        CandidateRows(networkToLocalNovel, updateNovelFromRemote, GetChapterSummaryByNovelId(chapters), siteOf)
}
