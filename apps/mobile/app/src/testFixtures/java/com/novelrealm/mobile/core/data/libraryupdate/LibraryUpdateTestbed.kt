package com.novelrealm.mobile.core.data.libraryupdate

import com.novelrealm.client.model.EditionChapterResponse
import com.novelrealm.client.model.EditionChaptersResponse
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRunner
import com.novelrealm.mobile.core.data.libraryupdate.run.ManualUpdate
import com.novelrealm.mobile.core.data.libraryupdate.run.RunnerParts
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerFirstStep
import com.novelrealm.mobile.core.data.libraryupdate.run.ServerStepParts
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateProgress
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateReport
import com.novelrealm.mobile.core.data.libraryupdate.work.JobInputs
import com.novelrealm.mobile.core.data.libraryupdate.work.JobOutputs
import com.novelrealm.mobile.core.data.libraryupdate.work.LibraryUpdateJob
import com.novelrealm.mobile.core.data.libraryupdate.work.QueueFeedback
import com.novelrealm.mobile.core.data.libraryupdate.work.RunProfile
import com.novelrealm.mobile.core.data.novel.LibraryNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.RemoteNovelUpdate
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.serverlist.EditionCursor
import com.novelrealm.mobile.core.data.source.ListingSource
import com.novelrealm.mobile.core.data.source.SourceCalls
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

private val ADDED = Instant.parse("2026-12-01T10:00:00Z")

/** A novel of the library on the source [source], its site list complete unless [complete] is false. */
fun libraryNovel(id: Long, source: Long = 1, complete: Boolean = true): Novel =
    networkNovel("Novel $id", source, "/novel/$id").copy(id = id, favoriteAt = ADDED,
        chapterListCompleteAt = ADDED.takeIf { complete })

/** [novel] as the library lists it: ten chapters, [read] of them read. */
fun entry(novel: Novel, read: Long = 10): LibraryNovel =
    LibraryNovel(novel, listOf(0L), totalChapters = 10, readCount = read, bookmarkCount = 0, latestUpload = null,
        chapterFetchedAt = null, lastRead = null)

fun chapterOf(novelId: Long, id: Long): Chapter = networkChapter(novelId, id.toInt()).copy(id = id)

/** The server's answer for [editionId]: the chapters [ids], after the cursor. */
fun edition(editionId: Long, vararg ids: Long) = EditionChaptersResponse(
    chapters = ids.map {
        EditionChapterResponse(address = "/chapter/$it", id = it, name = "Chapter $it", number = null,
            ordinal = it.toInt(), publishedAt = null, reportedAt = ADDED.toString())
    },
    editionId = editionId,
    more = false,
)

/**
 * The library update of the tests over [library]: the sites answer after [siteMillis] with [siteChapters], or fail
 * for the novels of [failing], the server after [serverMillis] with [serverEditions] for the [cursors] of the linked
 * novels.
 */
class LibraryUpdateTestbed(private val library: List<LibraryNovel>) {
    val calls = SourceCalls()
    val asked = CopyOnWriteArrayList<RemoteFetch>()
    val unattended = CopyOnWriteArrayList<Boolean>()
    val novels = library.associate { it.novel.id to it.novel }
    val preferences = LibraryPreferences(InMemoryPreferenceStore())
    val reports = mutableListOf<UpdateReport>()
    val manualUpdates = mutableListOf<ManualUpdate>()
    val linked = mutableListOf<List<Long>>()
    val logs = mutableListOf<String>()
    var categories = emptyList<Category>()
    var signedIn = true
    var current = true
    var syncs = 0
    var siteMillis = 0L
    var serverMillis = 0L
    val requestedEditions = mutableListOf<Long>()
    var cursors = emptyList<EditionCursor>()
    var serverEditions: List<EditionChaptersResponse>? = emptyList()
    var siteChapters: (Novel) -> List<Chapter> = { emptyList() }
    var failing: Set<Long> = emptySet()
    var onDownload: () -> Unit = {}

    val runner = LibraryUpdateRunner(RunnerParts(
        getNovel = { novels[it] },
        siteOf = { NovelSite(null, ListingSource("site-${it.source}", emptyList(), calls)) },
        fetch = ::fetch,
    ))

    fun job(time: TimeSource): LibraryUpdateJob {
        val step = ServerFirstStep(ServerStepParts(
            requestSync = { syncs++ },
            cursors = { cursors },
            chaptersAfter = { request ->
                requestedEditions += request.editions.map { it.editionId }
                delay(serverMillis)
                serverEditions
            },
            insert = { novelId, chapters -> chapters.map { chapterOf(novelId, it.serverChapterId) } },
        ), time = time)

        val inputs = JobInputs({ RunProfile("local", 1) }, { current }, { library }, { novels[it] }, { signedIn }, step)

        return LibraryUpdateJob(inputs, runner, preferences, JobOutputs(UpdateProgress { _, _, _ -> },
            { report, _ -> reports += report }, { onDownload() }, { linked += it },
            QueueFeedback(manual = { manualUpdates += it }), log = { logs += it })) { categories }
    }

    private suspend fun fetch(request: RemoteFetch): RemoteNovelUpdate {
        val site = "site-${request.novel.source}"

        calls.enter(site, request.novel.url)

        try {
            delay(siteMillis)
        } finally {
            calls.leave(site)
        }

        if (request.novel.id in failing) throw NoChaptersException(request.novel.url)

        asked += request
        unattended += currentCoroutineContext()[Unattended.Key] != null

        return RemoteNovelUpdate(request.novel, siteChapters(request.novel))
    }
}
