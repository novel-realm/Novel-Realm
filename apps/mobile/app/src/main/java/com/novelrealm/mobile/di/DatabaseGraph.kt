package com.novelrealm.mobile.di

import android.content.Context
import android.util.Log
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.categoryedit.CreateCategoryWithName
import com.novelrealm.mobile.core.data.categoryedit.DeleteCategory
import com.novelrealm.mobile.core.data.categoryedit.RenameCategory
import com.novelrealm.mobile.core.data.categoryedit.ReorderCategory
import com.novelrealm.mobile.core.data.categoryedit.ResetCategoryFlags
import com.novelrealm.mobile.core.data.categoryedit.SetDisplayMode
import com.novelrealm.mobile.core.data.categoryedit.SetSortModeForCategory
import com.novelrealm.mobile.core.data.chapterlookup.GetBookmarkedChaptersByNovelId
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChapterByUrlAndNovelId
import com.novelrealm.mobile.core.data.chapterlookup.GetChapterSummaryByNovelId
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.FinishChapter
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncOptions
import com.novelrealm.mobile.core.data.download.manager.Downloads
import com.novelrealm.mobile.core.data.chaptersync.InsertServerChapters
import com.novelrealm.mobile.core.data.chaptersync.SyncChaptersWithSource
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.history.GetHistory
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.history.GetTotalReadDuration
import com.novelrealm.mobile.core.data.history.RemoveHistory
import com.novelrealm.mobile.core.data.history.UpsertHistory
import com.novelrealm.mobile.core.data.library.favorite.GetDuplicateLibraryNovel
import com.novelrealm.mobile.core.data.library.favorite.GetFavorites
import com.novelrealm.mobile.core.data.library.favorite.GetLibraryNovel
import com.novelrealm.mobile.core.data.library.favorite.LibraryFollowUps
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.novelchange.SetNovelChapterFlags
import com.novelrealm.mobile.core.data.novelchange.SetNovelDefaultChapterFlags
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelFromRemote
import com.novelrealm.mobile.core.data.novelchange.UpdateNovelNotes
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novellookup.GetNovelByUrlAndSourceId
import com.novelrealm.mobile.core.data.novellookup.GetNovelWithChapters
import com.novelrealm.mobile.core.data.novellookup.NetworkToLocalNovel
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithFavoriteCount
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithNonLibraryNovel
import com.novelrealm.mobile.core.data.sourcedb.SetMigrateSorting
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.data.updates.GetUpdates
import com.novelrealm.mobile.core.database.driver.PROFILE_DATABASE_FOLDER
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sync.SyncRepository
import com.novelrealm.mobile.core.data.syncgraph.SyncDatabase
import com.novelrealm.mobile.core.data.syncgraph.SyncSignals
import com.novelrealm.mobile.core.data.updates.UpdatesRepository
import com.novelrealm.mobile.core.database.driver.AndroidDatabaseOpener
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.DeviceIdentity
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private const val DATABASE_LOG_TAG = "Database"

/**
 * The reading database of the profile open on the device, and its repositories. The sync opens the database of the
 * account signed in at launch, off the main thread, and switches it when the account changes; a repository called
 * before the first open waits for it. The sites of the index are stored as sources each time it loads.
 */
class DatabaseGraph(
    context: Context,
    scope: CoroutineScope,
    val signals: SyncSignals,
    catalog: () -> StateFlow<ExtensionCatalog>,
) {

    private val appContext: Context = context.applicationContext

    val profileFiles = ProfileFiles(appContext.getDatabasePath(PROFILE_DATABASE_FOLDER))

    val deviceIdentity = DeviceIdentity(File(appContext.noBackupFilesDir, "devices"))

    private val opener = AndroidDatabaseOpener(appContext)

    val profiles = ProfileDatabase(
        opener = opener,
        identity = deviceIdentity,
        io = Dispatchers.IO,
        log = { if (BuildConfig.DEBUG) Log.d(DATABASE_LOG_TAG, it) },
    )

    val handler = DatabaseHandler(profiles, Dispatchers.IO, signals.dirty)

    /** The databases of every profile, for what is read across the accounts of the phone. */
    val phoneDatabases = ProfileDatabases(profileFiles, opener, handler)

    val novelWriteLocks = NovelWriteLocks()

    // The folder is read when first used, never while the graph is built.
    val coverCache = CoverCache { appContext.getExternalFilesDir(null) ?: appContext.filesDir }

    /** What the sync reaches of the database. */
    val syncDatabase = SyncDatabase(profiles, profileFiles, handler, novelWriteLocks, coverCache)

    val novelRepository by lazy { NovelRepository(handler) }
    val libraryRepository by lazy { LibraryRepository(handler) }
    val chapterRepository by lazy { ChapterRepository(handler) }
    val chapterListRepository by lazy { ChapterListRepository(handler) }
    val positionRepository by lazy { PositionRepository(handler) }
    val historyRepository by lazy { HistoryRepository(handler) }
    val categoryRepository by lazy { CategoryRepository(handler) }
    val novelCategoryRepository by lazy { NovelCategoryRepository(handler) }
    val updatesRepository by lazy { UpdatesRepository(handler) }
    val sourceRepository by lazy { SourceRepository(handler) }
    val linkRepository by lazy { LinkRepository(handler) }
    val syncRepository by lazy { SyncRepository(handler) }

    init {
        scope.launch {
            combine(profiles.session.filterNotNull(), catalog()) { _, sites -> sites }
                .collectLatest { sourceRepository.storeCatalog(it) }
        }
    }
}

/** The preferences the interactors of the reading database read. */
class InteractorPreferences(val library: LibraryPreferences, val source: SourcePreferences)

/** The interactors of the reading database, Mihon's use cases, each made when first used. */
class ReadingInteractors(
    private val database: DatabaseGraph,
    private val preferences: InteractorPreferences,
    private val downloads: () -> Downloads,
    private val requestLink: suspend (novelId: Long) -> Unit,
) {

    val getNovel by lazy { GetNovel(database.novelRepository) }
    val getNovelByUrlAndSourceId by lazy { GetNovelByUrlAndSourceId(database.novelRepository) }
    val getNovelWithChapters by lazy { GetNovelWithChapters(database.novelRepository, database.chapterRepository) }
    val networkToLocalNovel by lazy { NetworkToLocalNovel(database.novelRepository, database.sourceRepository) }
    val getFavorites by lazy { GetFavorites(database.libraryRepository) }
    val getLibraryNovel by lazy { GetLibraryNovel(database.libraryRepository) }
    val getDuplicateLibraryNovel by lazy { GetDuplicateLibraryNovel(database.libraryRepository) }
    val fetchInterval by lazy { FetchInterval(getChaptersByNovelId) }
    val updateNovel by lazy { UpdateNovel(database.novelRepository, fetchInterval) }
    val updateNovelNotes by lazy { UpdateNovelNotes(database.novelRepository) }
    val setNovelChapterFlags by lazy { SetNovelChapterFlags(database.novelRepository) }
    val setNovelDefaultChapterFlags by lazy {
        SetNovelDefaultChapterFlags(preferences.library, setNovelChapterFlags, database.libraryRepository)
    }

    val updateNovelFromRemote by lazy {
        UpdateNovelFromRemote(database.novelRepository, syncChaptersWithSource, preferences.library,
            database.coverCache)
    }

    val toggleFavorite by lazy {
        ToggleFavorite(updateNovel, getDuplicateLibraryNovel, getCategories, setNovelCategories, preferences.library,
            LibraryFollowUps(database.coverCache, requestLink))
    }

    val getChapter by lazy { GetChapter(database.chapterRepository) }
    val getChapterByUrlAndNovelId by lazy { GetChapterByUrlAndNovelId(database.chapterRepository) }
    val getChaptersByNovelId by lazy { GetChaptersByNovelId(database.chapterRepository) }
    val getBookmarkedChaptersByNovelId by lazy { GetBookmarkedChaptersByNovelId(database.chapterRepository) }
    val getChapterSummaryByNovelId by lazy { GetChapterSummaryByNovelId(database.chapterRepository) }
    val setReadStatus by lazy {
        SetReadStatus(database.chapterRepository) { downloads().deleteDownload.onMarkedRead(it) }
    }

    val updateChapter by lazy { UpdateChapter(database.chapterRepository) }
    val finishChapter by lazy { FinishChapter(database.chapterRepository, database.signals.chapterFinished) }
    val syncChaptersWithSource by lazy {
        SyncChaptersWithSource(database.novelRepository, database.chapterListRepository, updateNovel,
            database.novelWriteLocks, ChapterSyncOptions(preferences.library) { novelId, chapters ->
                downloads().downloadedChapters.of(novelId, chapters)
            })
    }

    val insertServerChapters by lazy {
        InsertServerChapters(database.novelRepository, database.chapterListRepository, database.novelWriteLocks)
    }

    val getHistory by lazy { GetHistory(database.historyRepository) }
    val getTotalReadDuration by lazy { GetTotalReadDuration(database.historyRepository) }
    val getNextChapters by lazy {
        GetNextChapters(getChaptersByNovelId, getNovel, database.historyRepository, getChapter)
    }

    val removeHistory by lazy { RemoveHistory(database.historyRepository) }
    val upsertHistory by lazy { UpsertHistory(database.historyRepository) }

    val getCategories by lazy { GetCategories(database.categoryRepository, database.novelCategoryRepository) }
    val setNovelCategories by lazy { SetNovelCategories(database.novelCategoryRepository) }
    val createCategoryWithName by lazy { CreateCategoryWithName(database.categoryRepository, preferences.library) }
    val renameCategory by lazy { RenameCategory(database.categoryRepository) }
    val reorderCategory by lazy { ReorderCategory(database.categoryRepository) }
    val deleteCategory by lazy { DeleteCategory(database.categoryRepository) }
    val setSortModeForCategory by lazy { SetSortModeForCategory(preferences.library, database.categoryRepository) }
    val setDisplayMode by lazy { SetDisplayMode(preferences.library) }
    val resetCategoryFlags by lazy { ResetCategoryFlags(preferences.library, database.categoryRepository) }

    val getUpdates by lazy { GetUpdates(database.updatesRepository) }
    val getSourcesWithFavoriteCount by lazy {
        GetSourcesWithFavoriteCount(database.libraryRepository, database.sourceRepository, preferences.source)
    }

    val setMigrateSorting by lazy { SetMigrateSorting(preferences.source) }
    val getSourcesWithNonLibraryNovel by lazy {
        GetSourcesWithNonLibraryNovel(database.libraryRepository, database.sourceRepository)
    }
}
