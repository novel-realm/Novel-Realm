package com.novelrealm.mobile.core.data.download.manager

import android.content.Context
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptersync.DownloadedChapters
import com.novelrealm.mobile.core.data.download.files.AndroidStorageMeter
import com.novelrealm.mobile.core.data.download.files.ChapterDownloadWriter
import com.novelrealm.mobile.core.data.download.files.DownloadCache
import com.novelrealm.mobile.core.data.download.files.DownloadCacheDisk
import com.novelrealm.mobile.core.data.download.files.DownloadDiskIndex
import com.novelrealm.mobile.core.data.download.files.DownloadProvider
import com.novelrealm.mobile.core.data.download.files.DownloadSpaceCheck
import com.novelrealm.mobile.core.data.download.files.DownloadTargets
import com.novelrealm.mobile.core.data.download.files.SourceKeys
import com.novelrealm.mobile.core.data.download.files.scanDownloads
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadQueue
import com.novelrealm.mobile.core.data.download.queue.DownloadQueueRunner
import com.novelrealm.mobile.core.data.download.queue.DownloadRunInput
import com.novelrealm.mobile.core.data.download.queue.DownloadStore
import com.novelrealm.mobile.core.data.download.queue.Downloader
import com.novelrealm.mobile.core.data.download.queue.DownloaderParts
import com.novelrealm.mobile.core.data.download.queue.StoredDownload
import com.novelrealm.mobile.core.data.download.storage.StorageRepository
import com.novelrealm.mobile.core.data.download.storage.UnreadOnPhone
import com.novelrealm.mobile.core.data.download.work.AndroidDownloadNetwork
import com.novelrealm.mobile.core.data.download.work.DownloadNotifier
import com.novelrealm.mobile.core.data.download.work.DownloadQueueRepository
import com.novelrealm.mobile.core.data.download.work.DownloadWorker
import com.novelrealm.mobile.core.data.download.work.DownloadWorkerParts
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSources
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * What the downloads are built from: the profile open and those of the phone, the settings, and the sources, read when
 * first used.
 */
class DownloadsInput(
    val profiles: ProfileDatabase,
    val phone: ProfileDatabases,
    val preferences: DownloadPreferences,
    val library: LibraryPreferences,
    val base: BasePreferences,
    val registry: () -> SourceRegistry,
)

/**
 * The downloads of the app, each part made once: the files every profile shares under the app's own folder, the queue
 * of the open profile, restored when a profile opens, and the work that downloads it.
 */
class Downloads(context: Context, input: DownloadsInput, scope: CoroutineScope, io: CoroutineContext) {

    private val appContext = context.applicationContext
    private val handler = input.phone.handler
    private val sources = SourceRepository(handler)
    private val novelSources by lazy { NovelSources(sources, input.registry()) }
    private val novels = NovelRepository(handler)
    private val chapters = ChapterRepository(handler)
    private val provider = DownloadProvider(
        root = File(appContext.filesDir, DOWNLOADS_FOLDER),
        sourceKeys = SourceKeys { sources.getSource(it)?.key },
        io = io,
    )

    private val cache = DownloadCache(scope, DownloadCacheDisk(
        scan = { scanDownloads(provider.root) },
        index = DownloadDiskIndex(File(appContext.cacheDir, INDEX_FILE)),
    ), io)

    private val space = DownloadSpaceCheck(AndroidStorageMeter(appContext))
    private val network = AndroidDownloadNetwork(appContext)
    private val targets = DownloadTargets(provider, cache, space)
    private val store = DownloadStore(handler)
    private val queue = DownloadQueue(store)
    private val notifier = DownloadNotifier(appContext, queue.queueState) { input.profiles.session.value?.key?.name }
    private val lookups = DownloadLookups(
        novels = novels,
        chapters = chapters,
        categories = NovelCategoryRepository(handler),
        allCategories = CategoryRepository(handler)::getAll,
        sources = { novelSources.of(it).source },
        preferences = input.preferences,
    )

    private val runner = DownloadQueueRunner(
        scope = scope,
        input = DownloadRunInput(queue, input.preferences.parallelSourceLimit.changes()),
        writer = ChapterDownloadWriter(targets, notifier, io),
        notifier = notifier,
        io = io,
    )

    private val downloader = Downloader(DownloaderParts(queue, store, runner, notifier)) { resolve(it) }

    val manager = DownloadManager(
        downloader = downloader,
        targets = targets,
        pendingDeleter = DownloadPendingDeleter(File(appContext.filesDir, PENDING_FILE)),
        lookups = lookups,
        work = DownloadWorker.Control(appContext),
        io = io,
    )

    val deleteDownload = DeleteDownload(manager, UnreadOnPhone(input.phone))

    /** The downloads of the chapters a list shows, for the novel page, Updates and the library. */
    val listing = ChapterDownloads(manager, input.base.downloadedOnly.changes())

    val reader = ReaderDownloads(manager, deleteDownload,
        GetNextChapters(GetChaptersByNovelId(chapters), GetNovel(novels), HistoryRepository(handler),
            GetChapter(chapters)),
        input.library)

    val queueRepository = DownloadQueueRepository(manager, network, input.preferences)

    val storage = StorageRepository(manager, space, File(appContext.cacheDir, CHAPTER_CACHE_FOLDER), io)

    /** The worker of the downloads, for the WorkManager configuration of the app. */
    val workerFactory = DownloadWorker.Factory {
        DownloadWorkerParts(downloader, network, input.preferences, notifier)
    }

    /** Which chapters of a novel are downloaded, for the chapter list to keep those its site drops. */
    val downloadedChapters = DownloadedChapters { novelId, chapters ->
        novels.getNovelOrNull(novelId)?.let { cache.getDownloadedChapterIds(chapters, it) }.orEmpty()
    }

    init {
        scope.launch {
            input.profiles.session.filterNotNull().map { it.generation }.distinctUntilChanged().collectLatest {
                downloader.restore()
                queue.lost().collect(downloader::dequeue)
            }
        }

        scope.launch {
            if (input.library.autoClearChapterCache.get()) storage.clearChapterCache()
        }
    }

    /** Ends the downloads of the profile open, before its database closes; its stored queue waits for its return. */
    suspend fun closing() = downloader.close()

    /** The downloads of the stored queue whose chapter, novel and source the profile still has, in its order. */
    private suspend fun resolve(stored: List<StoredDownload>): List<Download> {
        val novelsById = stored.map { it.novelId }.distinct()
            .mapNotNull { novels.getNovelOrNull(it) }
            .associateBy { it.id }
        val chaptersById = chapters.getChaptersByNovelIds(novelsById.keys.toList()).values.flatten()
            .associateBy { it.id }
        val sourcesById = novelsById.values.distinctBy { it.source }
            .associate { it.source to lookups.sources.sourceOf(it) }

        return stored.mapNotNull { item ->
            val novel = novelsById[item.novelId] ?: return@mapNotNull null
            val chapter = chaptersById[item.chapterId] ?: return@mapNotNull null
            val source = sourcesById[novel.source] ?: return@mapNotNull null

            Download(source, novel, chapter)
        }
    }

    companion object {
        /** The folder of the downloaded texts, under the app's files. */
        const val DOWNLOADS_FOLDER = "downloads"

        /** The folder of the reader's text cache, which ChapterCache keeps and the storage settings clear. */
        const val CHAPTER_CACHE_FOLDER = "chapter_cache"
        private const val INDEX_FILE = "dl_index_cache_v1"
        private const val PENDING_FILE = "downloads_pending_deletion.json"
    }
}
