package com.novelrealm.mobile.core.data.download

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.download.files.ChapterDownloadWriter
import com.novelrealm.mobile.core.data.download.files.DownloadCache
import com.novelrealm.mobile.core.data.download.files.DownloadCacheDisk
import com.novelrealm.mobile.core.data.download.files.DownloadDiskIndex
import com.novelrealm.mobile.core.data.download.files.DownloadProvider
import com.novelrealm.mobile.core.data.download.files.DownloadSpaceCheck
import com.novelrealm.mobile.core.data.download.files.DownloadTargets
import com.novelrealm.mobile.core.data.download.files.SourceKeys
import com.novelrealm.mobile.core.data.download.files.StorageMeter
import com.novelrealm.mobile.core.data.download.files.scanDownloads
import com.novelrealm.mobile.core.data.download.manager.DeleteDownload
import com.novelrealm.mobile.core.data.download.manager.DownloadLookups
import com.novelrealm.mobile.core.data.download.manager.DownloadManager
import com.novelrealm.mobile.core.data.download.manager.DownloadPendingDeleter
import com.novelrealm.mobile.core.data.download.manager.DownloadWorkControl
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadError
import com.novelrealm.mobile.core.data.download.queue.DownloadNotifierBridge
import com.novelrealm.mobile.core.data.download.queue.DownloadQueue
import com.novelrealm.mobile.core.data.download.queue.DownloadQueueRunner
import com.novelrealm.mobile.core.data.download.queue.DownloadRunInput
import com.novelrealm.mobile.core.data.download.queue.DownloadStore
import com.novelrealm.mobile.core.data.download.queue.DownloadWarning
import com.novelrealm.mobile.core.data.download.queue.Downloader
import com.novelrealm.mobile.core.data.download.queue.DownloaderParts
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private const val START_TIME = 1_700_000_000_000L
private const val ONE_TERABYTE = 1L shl 40

/** The family key of the site every test novel comes from, and the source id it gives. */
const val TEST_SITE_KEY = "royalroad"
val TEST_SOURCE_ID: Long = HttpSource.generateId(TEST_SITE_KEY)

/** A site that answers each chapter's text as [answer] says, counting the requests in [requests]. */
class TextSource(var answer: suspend (SChapter) -> String = { "Text of ${it.url}" }) : Source {
    val requests = mutableListOf<String>()

    override val id: Long = TEST_SOURCE_ID
    override val name: String = "Royal Road"
    override val supportsLatest: Boolean = false

    override suspend fun getPopularNovel(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getLatestUpdates(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList) =
        NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getNovelUpdate(novel: SNovel, chapters: List<SChapter>, fetchDetails: Boolean,
        fetchChapters: Boolean) = SNovelUpdate(novel, emptyList())

    override suspend fun getChapterText(chapter: SChapter): String {
        requests += chapter.url

        return answer(chapter)
    }
}

/** What the downloader told the member, in order. */
class RecordingNotifier : DownloadNotifierBridge {
    val errors = mutableListOf<DownloadError>()
    val warnings = mutableListOf<DownloadWarning>()
    var completed = 0
    var paused = 0

    override fun onProgressChange(download: Download) = Unit

    override fun onPaused() {
        paused++
    }

    override fun onComplete() {
        completed++
    }

    override fun onWarning(warning: DownloadWarning) {
        warnings += warning
    }

    override fun onError(error: DownloadError) {
        errors += error
    }

    override fun dismissProgress() = Unit
}

/** A storage with [available] bytes left of [total]. */
class FakeStorageMeter(var available: Long = ONE_TERABYTE, var total: Long = 2 * ONE_TERABYTE) : StorageMeter {
    override fun availableBytes(file: File): Long = available

    override fun totalBytes(file: File): Long = total
}

/** The work of the downloads, run in [scope] rather than by WorkManager. */
class InlineWork(private val scope: CoroutineScope) : DownloadWorkControl {
    lateinit var downloader: Downloader
    var starts = 0

    override val isRunning = MutableStateFlow(false)

    override fun start() {
        starts++
        scope.launch { downloader.start() }
    }
}

/**
 * The download stack over a profile database in memory and a folder of its own, as the app builds it, with a fake site,
 * a fake storage and the downloader run in [scope] on [io]; the queue is stored through [storeHandler].
 */
class DownloadTestbed private constructor(val db: DatabaseFixture, val scope: CoroutineScope, io: CoroutineContext,
    storeHandler: DatabaseHandler = db.handler) {
    val root: File = Files.createTempDirectory("downloads").toFile()
    val source = TextSource()
    val notifier = RecordingNotifier()
    val meter = FakeStorageMeter()
    val preferences = DownloadPreferences(InMemoryPreferenceStore())
    val store = DownloadStore(storeHandler)
    val queue = DownloadQueue(store)
    var now = START_TIME
    var scans = 0

    val provider = DownloadProvider(root, SourceKeys { if (it == TEST_SOURCE_ID) TEST_SITE_KEY else null }, io)
    val cache = DownloadCache(scope, DownloadCacheDisk({
        scans++
        scanDownloads(root)
    }, DownloadDiskIndex(File(root.parentFile, "${root.name}.index")), { now }), io)

    val targets = DownloadTargets(provider, cache, DownloadSpaceCheck(meter))
    val writer = ChapterDownloadWriter(targets, notifier, io) { now }
    private val runner = DownloadQueueRunner(scope,
        DownloadRunInput(queue, preferences.parallelSourceLimit.changes()) { now }, writer, notifier, io)
    val downloader = Downloader(DownloaderParts(queue, store, runner, notifier)) { stored ->
        stored.mapNotNull { item ->
            val novel = NovelRepository(db.handler).getNovelOrNull(item.novelId)
            val chapter = ChapterRepository(db.handler).getChapterById(item.chapterId)

            if (novel == null || chapter == null) null else Download(source, novel, chapter)
        }
    }

    val work = InlineWork(scope).also { it.downloader = downloader }
    val pendingDeleter = DownloadPendingDeleter(File(root.parentFile, "${root.name}.pending.json"))
    val lookups = DownloadLookups(NovelRepository(db.handler), ChapterRepository(db.handler),
        NovelCategoryRepository(db.handler), CategoryRepository(db.handler)::getAll,
        { if (it.source == TEST_SOURCE_ID) source else null }, preferences)
    val manager = DownloadManager(downloader, targets, pendingDeleter, lookups, work, io)

    /** The addresses of the chapters another account of the phone has still to read. */
    val unreadByAnother = mutableSetOf<String>()
    val deleteDownload = DeleteDownload(manager) { _, _, urls -> urls.filterTo(HashSet()) { it in unreadByAnother } }

    /** A novel of the test site in the library, with [count] chapters numbered from 1, the newest listed first. */
    suspend fun novelWithChapters(count: Int, title: String = "A River"): Pair<Novel, List<Chapter>> {
        val novel = db.novel(title, TEST_SOURCE_ID)
        val chapters = (1..count).map { networkChapter(novel.id, it).copy(sourceOrder = (count - it).toLong()) }

        return novel to ChapterListRepository(db.handler).updateFromRemote(ChapterListChange(added = chapters))
    }

    /** The file [chapter] of [novel] is downloaded to. */
    fun fileOf(novel: Novel, chapter: Chapter): File = File(File(File(root, TEST_SITE_KEY),
        DownloadProvider.getNovelDirName(novel.url)), DownloadProvider.getChapterFileName(chapter.url))

    /** Writes [chapter] of [novel] on disk as a download left from an earlier install would be. */
    fun writeOnDisk(novel: Novel, chapter: Chapter, text: String = "Text of ${chapter.url}"): File =
        fileOf(novel, chapter).apply {
            parentFile.mkdirs()
            writeText(text)
        }

    companion object {
        suspend fun open(scope: CoroutineScope, io: CoroutineContext): DownloadTestbed =
            DownloadTestbed(DatabaseFixture.open(), scope, io)

        /** The downloads with the queue stored on [storeIo], whose writes then wait for their turn on it. */
        suspend fun withStoreOn(scope: CoroutineScope, io: CoroutineContext,
            storeIo: CoroutineContext): DownloadTestbed {
            val db = DatabaseFixture.open()

            return DownloadTestbed(db, scope, io, DatabaseHandler(db.profiles, storeIo))
        }

        /** The downloads over [db], which another testbed opened, their queue stored through [storeHandler]. */
        fun over(db: DatabaseFixture, scope: CoroutineScope, io: CoroutineContext,
            storeHandler: DatabaseHandler = db.handler): DownloadTestbed = DownloadTestbed(db, scope, io, storeHandler)
    }
}
