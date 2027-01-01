package com.novelrealm.mobile.core.data.chaptertext

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.positionOf
import com.novelrealm.mobile.core.data.chaptercache.CachedChapter
import com.novelrealm.mobile.core.data.chaptercache.ChapterTextLoader
import com.novelrealm.mobile.core.data.chaptercache.MissingSourceException
import com.novelrealm.mobile.core.data.chaptercache.TextRequest
import com.novelrealm.mobile.core.data.chapterlookup.getChapterSort
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novellookup.toSChapter
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * What the server calls the chapter read and its novel, null until the link lane reported them, the [standing] of the
 * novel's report, and whether it is [settled]: done, with no other waiting, so that a chapter still without an id is
 * one the server left out.
 */
data class CommunityLink(
    val serverChapterId: Long? = null,
    val serverChapterNumber: Long? = null,
    val serverNovelId: Long? = null,
    val standing: LinkStanding = LinkStanding.NONE,
    val settled: Boolean = false,
)

/**
 * The pieces of the reader's repository: the profile's database, its rows, the texts and their preparation, and
 * [completeList], which asks the server and the site for the chapters the phone lacks of a novel, around the one read,
 * and never fails.
 */
class ReaderSources(
    val handler: DatabaseHandler,
    val chapters: ChapterRepository,
    val novels: NovelRepository,
    val texts: ChapterTextLoader,
    val preparation: ChapterPreparation,
    val completeList: suspend (novel: Novel, reading: Long) -> Unit = { _, _ -> },
)

/**
 * What the reader reads, all of it from the phone: the chapter's row, its novel and the novel's chapters, the position
 * kept for it, the server ids the link lane wrote, and the text, which [ChapterTextLoader] finds. [requestLinkWork]
 * starts the link lane once a job waits for it.
 */
class ReaderRepository(
    private val sources: ReaderSources,
    private val requestLinkWork: suspend () -> Unit,
    private val clock: Clock = Clock.System,
) {

    private val handler get() = sources.handler
    private val sites = SourceRepository(handler)
    private val knownSites = ConcurrentHashMap<Long, StoredSource>()

    val preparation: ChapterPreparation get() = sources.preparation
    val completeList: suspend (novel: Novel, reading: Long) -> Unit get() = sources.completeList

    suspend fun getChapter(chapterId: Long): Chapter? = sources.chapters.getChapterById(chapterId)

    suspend fun getNovel(novelId: Long): Novel? = sources.novels.getNovelOrNull(novelId)

    /**
     * The chapters of [novel] from the first to the last, in the order of the novel's sort, as Mihon's reader. The ones
     * its site removed are among them while they are downloaded, as on the novel page, unless the site lists their
     * number again under another address; the one [opened] always is, so that it leads to those around it.
     */
    suspend fun getChapters(novel: Novel, opened: Chapter): List<Chapter> {
        val (removed, listed) = sources.chapters.getChaptersByNovelId(novel.id, withRemoved = true)
            .partition { it.removedAt != null }
        val numbers = listed.filter { it.isRecognizedNumber }.mapTo(HashSet()) { it.chapterNumber }
        val kept = removed.filter {
            it.id == opened.id ||
                (it.chapterNumber !in numbers && sources.texts.isDownloaded(textRequest(novel, it)))
        }

        return (listed + kept).sortedWith(getChapterSort(novel, sortDescending = false))
    }

    /** The position kept for [chapterId], whoever wrote it: this reader, or another device through the sync. */
    fun subscribePosition(chapterId: Long): Flow<ChapterPosition?> =
        handler.subscribeToOneOrNull {
            chapter_positionQueries.getPosition(chapterId, positionOf)
        }.distinctUntilChanged()

    /** The server ids of [chapterId] and its novel [novelId], which arrive when the link lane reports the novel. */
    fun subscribeLink(chapterId: Long, novelId: Long): Flow<CommunityLink> = combine(
        handler.subscribeToOneOrNull { chapter_linkQueries.getLink(chapterId) },
        handler.subscribeToOneOrNull { novel_linkQueries.getLink(novelId) },
        handler.subscribeToOneOrNull { link_jobQueries.getJob(novelId) },
    ) { chapter, novel, job ->
        CommunityLink(chapter?.server_chapter_id, chapter?.server_number, novel?.server_novel_id,
            LinkStanding.of(job, clock.now()), settled = job == null && novel?.server_edition_id != null)
    }.distinctUntilChanged()

    /** Asks the link lane for the server ids of [novelId] before any other novel, as a community surface needs them. */
    suspend fun requestLink(novelId: Long) {
        val now = clock.now().toEpochMilliseconds()

        handler.write { database.link_jobQueries.enqueue(novelId, LinkReason.COMMUNITY.priority, now) }
        requestLinkWork()
    }

    /** The family that stores the texts or the listing variant that supplies their language, even offline. */
    suspend fun site(id: Long): StoredSource? = knownSites[id] ?: sites.getSource(id)?.also {
        if (it.installed) knownSites[id] = it
    }

    /** What to ask for the text of [chapter] of [novel]: its address on the site of the novel's family. */
    suspend fun textRequest(novel: Novel, chapter: Chapter): TextRequest {
        val cached = CachedChapter(site(novel.source)?.family.orEmpty(), chapter.url)

        return TextRequest(cached, novel.url, novel.source, chapter.toSChapter())
    }

    /** The text of [request] if the memory holds it, without suspending. */
    fun peekText(request: TextRequest): String? = sources.texts.peek(request)

    /** Use the installed source to resolve the public chapter page even for a chapter read offline. */
    suspend fun chapterUrl(request: TextRequest): String? = try {
        sources.texts.pageUrl(request)?.toHttpUrlOrNull()
            ?.takeIf { it.username.isEmpty() && it.password.isEmpty() }?.toString()
    } catch (_: IllegalArgumentException) {
        // A malformed source link must not prevent a downloaded chapter from opening.
        null
    }

    /**
     * The text of [request], from the memory, the download, the cache or the site, or why none came: the site's
     * failure as the reader words it, a lost connection, or a source that is not installed.
     */
    suspend fun loadText(request: TextRequest): ApiResult<String> {
        val result = sourceResult { sources.texts.load(request) }
        val failure = result.exceptionOrNull() ?: return ApiResult.Success(result.getOrThrow())

        return when (failure) {
            is MissingSourceException -> ApiResult.Error(null, site(request.sourceId)?.name.orEmpty(),
                ApiErrorKind.Http, reason = SOURCE_MISSING)
            is IOException -> failure.toSiteError(sources.texts.pageUrl(request))
            is ExtensionException -> extensionError(sources.texts.pageUrl(request), failure.message)
            else -> siteError(SiteFailure.DOWN, sources.texts.pageUrl(request), failure.message)
        }
    }
}

/** Why a text could not come from a site: its source is not installed. The message of the error is its name. */
const val SOURCE_MISSING = "SOURCE_MISSING"
