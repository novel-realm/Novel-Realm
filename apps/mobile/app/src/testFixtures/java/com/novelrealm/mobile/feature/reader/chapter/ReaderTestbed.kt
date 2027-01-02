package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.chaptercache.CacheFolders
import com.novelrealm.mobile.core.data.chaptercache.CachedChapter
import com.novelrealm.mobile.core.data.chaptercache.ChapterCache
import com.novelrealm.mobile.core.data.chaptercache.ChapterTextLoader
import com.novelrealm.mobile.core.data.chaptercache.DownloadedTexts
import com.novelrealm.mobile.core.data.chaptermark.FinishChapter
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.chaptertext.ChapterPreparation
import com.novelrealm.mobile.core.data.chaptertext.ProgressPreferences
import com.novelrealm.mobile.core.data.chaptertext.ProgressWrites
import com.novelrealm.mobile.core.data.chaptertext.ReaderDownloads
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.chaptertext.ReaderRepository
import com.novelrealm.mobile.core.data.chaptertext.ReaderSources
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.UpsertHistory
import com.novelrealm.mobile.core.data.link.ChapterLink
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.syncprofile.ProfileWrites
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.reader.ReaderPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope

/** The family of the sites of the reader's tests, under which their texts are kept. */
const val READER_FAMILY = "royalroad"

/** The text a site gives for the chapter at [url]: two paragraphs that name it. */
fun siteText(url: String): String = "Text of $url.\nSecond paragraph of $url."

/** A site whose chapters read as [siteText], or throw [failure]; [read] lists the chapters it was asked for. */
class TextSource : CatalogueSource {
    val read = mutableListOf<String>()
    val unattended = mutableListOf<String>()
    var failure: IOException? = null

    override val id: Long = 1
    override val name: String = "Royal Road"
    override val lang: String = "en"
    override val supportsLatest: Boolean = false

    override suspend fun getPopularNovel(page: Int): NovelsPage = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getLatestUpdates(page: Int): NovelsPage = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage =
        NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getNovelUpdate(novel: SNovel, chapters: List<SChapter>, fetchDetails: Boolean,
        fetchChapters: Boolean): SNovelUpdate = SNovelUpdate(novel, chapters)

    override suspend fun getChapterText(chapter: SChapter): String {
        read += chapter.url

        if (currentCoroutineContext()[Unattended.Key] != null) unattended += chapter.url

        failure?.let { throw it }

        return siteText(chapter.url)
    }
}

/** The preparation of the texts, recorded: the chapters shaped from their paragraph. */
class RecordedPreparation : ChapterPreparation {
    val shaped = mutableListOf<Pair<Long, Int>>()

    override fun shapeText(chapterId: Long, content: String, block: Int) {
        shaped += chapterId to block
    }
}

/**
 * What the reader asks of the downloads, recorded by the address of each chapter: the next chapter it downloads
 * ahead from, and each chapter finished, behind which the downloads choose what to delete. [queued] stands for the
 * download queue, [queuedFirst] records the chapters put back first.
 */
class RecordedDownloads : ReaderDownloads {
    val aheadFrom = mutableListOf<String>()
    val finished = mutableListOf<String>()
    var pendingDeletions = 0
    val queued = mutableSetOf<Long>()
    val queuedFirst = mutableListOf<Long>()

    override suspend fun cancelQueued(chapterId: Long): Boolean = queued.remove(chapterId)

    override suspend fun queueFirst(chapterId: Long) {
        queuedFirst += chapterId
    }

    override suspend fun downloadAhead(novel: Novel, current: Chapter, next: Chapter) {
        aheadFrom += next.url
    }

    override suspend fun deleteAfterRead(novel: Novel, chapters: List<Chapter>, finished: Chapter) {
        this.finished += finished.url
    }

    override suspend fun deletePending() {
        pendingDeletions++
    }
}

/**
 * The reader on a profile database in memory: its texts from [source], the downloads under [folder] and the cache,
 * its writes on [scope]'s background, its preferences in memory. [dispatcher] stands for the IO dispatcher.
 */
class ReaderTestbed private constructor(
    val database: DatabaseFixture,
    val folder: File,
    scope: TestScope,
    dispatcher: TestDispatcher,
) {
    val source = TextSource()
    val preferences = InMemoryPreferenceStore()
    val preparation = RecordedPreparation()
    val downloads = RecordedDownloads()
    val anchors = FakeAnnotationAnchorApi()
    val downloadedTexts = DownloadedTexts(File(folder, "downloads"))
    val cache = ChapterCache(CacheFolders(File(folder, "entries"), File(folder, "indexes")), scope.backgroundScope,
        dispatcher)
    val texts = ChapterTextLoader(downloadedTexts, cache, { source.takeIf { isInstalled } }, dispatcher)

    /** False once the extension of the source is removed. */
    var isInstalled = true
    var linkRequests = 0
        private set

    /** What the site and the server list of a novel whose chapters the phone holds in part. */
    var completeList: suspend (novel: Novel, reading: Long) -> Unit = { _, _ -> }

    val readerRepository = ReaderRepository(
        ReaderSources(database.handler, ChapterRepository(database.handler), NovelRepository(database.handler),
            texts, preparation) { novel, reading -> completeList(novel, reading) },
        requestLinkWork = { linkRequests++ },
    )

    val progressRepository: ReaderProgressRepository = ChapterRepository(database.handler).let { chapters ->
        ReaderProgressRepository(
            ProfileWrites(database.profiles, scope.backgroundScope),
            ProgressWrites(PositionRepository(database.handler), FinishChapter(chapters), UpdateChapter(chapters),
                UpsertHistory(HistoryRepository(database.handler)), ChapterListRepository(database.handler)),
            ProgressPreferences(BasePreferences(preferences), LibraryPreferences(preferences),
                DownloadPreferences(preferences)),
            downloads,
        )
    }

    val anchorRepository = AnchorRepository(anchors, dispatcher)

    /** Writes [content] as the download of the chapter at [url] of the novel at [novelUrl]. */
    fun download(novelUrl: String, url: String, content: String) {
        downloadedTexts.file(CachedChapter(READER_FAMILY, url), novelUrl).apply { parentFile?.mkdirs() }
            .writeText(content)
    }

    /** The server knows [chapter] as [serverChapterId], a chapter of its novel [serverNovelId]. */
    suspend fun link(chapter: Chapter, serverNovelId: Long, serverChapterId: Long) {
        val links = LinkRepository(database.handler)

        links.setNovelIds(chapter.novelId, serverNovelId, null)
        links.setChapterLinks(listOf(ChapterLink(chapter.id, serverChapterId, 1)))
    }

    /** The reader opened on the chapter [chapterId], signed in or out as [session] is. */
    fun viewModel(chapterId: Long, session: SessionStore): ReaderViewModel =
        viewModel(SavedStateHandle(mapOf("chapterId" to chapterId)), session)

    /** The reader opened as [saved] says: the arguments of its route, and what it kept if its process was ended. */
    fun viewModel(saved: SavedStateHandle, session: SessionStore): ReaderViewModel = ReaderViewModel(saved,
        readerRepository, progressRepository, ReaderPreferences(preferences), session, anchorRepository)

    companion object {
        /** Opens the database and names the family of the site of the novels, source 1, [READER_FAMILY]. */
        suspend fun open(scope: TestScope, dispatcher: TestDispatcher): ReaderTestbed {
            // Registers the SQLite driver from the class loader of the test: under Robolectric, a driver another
            // sandbox registered is not visible to this one.
            Class.forName("org.sqlite.JDBC")

            val fixture = DatabaseFixture.open()

            fixture.handler.write {
                database.sourceQueries.upsert(1, READER_FAMILY, READER_FAMILY, "Royal Road", "en", true)
            }

            return ReaderTestbed(fixture, Files.createTempDirectory("reader").toFile(), scope, dispatcher)
        }
    }
}
