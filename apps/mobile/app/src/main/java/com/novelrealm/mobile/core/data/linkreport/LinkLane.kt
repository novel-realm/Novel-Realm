package com.novelrealm.mobile.core.data.linkreport

import com.novelrealm.client.api.SheetApi
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncInput
import com.novelrealm.mobile.core.data.chaptersync.SyncChaptersWithSource
import com.novelrealm.mobile.core.data.link.LinkFailure
import com.novelrealm.mobile.core.data.link.LinkJob
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sheetreport.SourceSheet
import com.novelrealm.mobile.core.data.sheetreport.chaptersToReport
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.withContext

/**
 * The site a novel is reported under: the [key] and language of the variant that listed it, else of its [family], the
 * key the novel is stored under, and its source when installed. Nothing is reported of a [personal] one.
 */
class LaneSite(
    val key: String,
    val language: String,
    val source: Source?,
    val family: String = key,
    val personal: Boolean = false,
)

/**
 * What the link lane reads and writes, all on the open profile's database, the [sites] of its novels, and the work a
 * migration [movedFrom] to a novel, which its first report joins.
 */
data class LinkLaneParts(
    val jobs: LinkJobRepository,
    val novels: NovelRepository,
    val chapters: ChapterRepository,
    val links: LinkRepository,
    val sites: suspend (Novel) -> LaneSite?,
    val sync: SyncChaptersWithSource,
    val movedFrom: suspend (family: String, url: String) -> Long?,
)

/**
 * Drains `link_job`, the most urgent novel first, read again after each so that one a member waits on goes next: each
 * is reported to the server with its chapters, so that the community surfaces can reach it. A novel whose site list is
 * not complete has it completed first, so that a first report never carries a partial paged list, which would mark the
 * chapters reported later as listed late.
 */
class LinkLane(private val parts: LinkLaneParts, api: SheetApi, locks: NovelWriteLocks,
    private val clock: Clock = Clock.System) {

    private val reporter = SheetReporter(api, parts.links, locks)

    /** Reports every due novel, one after the other. */
    suspend fun drain() {
        var due = nextDue()

        while (due != null) {
            run(due)
            due = nextDue()
        }
    }

    /** When the next job is due, for the lane to sleep until then. */
    suspend fun nextAt(): Instant? = parts.jobs.nextAt()

    private suspend fun nextDue(): LinkJob? = parts.jobs.dueJobs(clock.now(), limit = 1).firstOrNull()

    private suspend fun run(job: LinkJob) {
        // Whatever fails waits its turn again, or this job would hold back those behind it at each run
        val outcome = sourceResult { withContext(Unattended) { report(job.novelId) } }
            .getOrElse { LinkOutcome.Later(it.message.orEmpty()) }
        val now = clock.now()

        when (outcome) {
            LinkOutcome.Linked -> parts.jobs.remove(job.novelId)
            is LinkOutcome.Later -> {
                // Only this novel waits: the hourly limit counts the works new to the server, and the others still go
                val asked = outcome.wait?.let { LinkFailure(now + it, outcome.error, counted = false) }
                val failure = asked ?: LinkFailure(LinkBackoff.later(now, job.attempts), outcome.error)

                parts.jobs.recordFailure(job.novelId, failure)
            }
            is LinkOutcome.Refused ->
                parts.jobs.recordFailure(job.novelId, LinkFailure(LinkBackoff.refused(now), outcome.error, now))
            LinkOutcome.Personal -> parts.jobs.recordFailure(job.novelId, LinkFailure(null, PERSONAL, now))
        }
    }

    private suspend fun report(novelId: Long): LinkOutcome {
        val novel = parts.novels.getNovelOrNull(novelId)
        val site = novel?.let { parts.sites(it) }
        val sheet = if (novel == null || site == null || site.personal) null else sheetOf(novel, site)

        return when {
            novel == null -> LinkOutcome.Linked
            site?.personal == true -> LinkOutcome.Personal
            sheet == null -> LinkOutcome.Later(NO_LIST)
            sheet.chapters.isEmpty() && parts.links.getNovelLink(novelId)?.serverEditionId != null -> LinkOutcome.Linked
            else -> reporter.report(novelId, sheet)
        }
    }

    /** The sheet of [novel] once its [site] list is complete, with the chapters this report sends; null before. */
    private suspend fun sheetOf(novel: Novel, site: LaneSite): SourceSheet? {
        val listed = site.source?.let { completeList(novel, it) } ?: return null
        val linked = parts.links.getChapterLinks(novel.id).mapTo(HashSet()) { it.chapterId }
        val chapters = chaptersToReport(site.key, parts.chapters.getChaptersByNovelId(novel.id), linked)

        // A first report of a migration's target joins the work of the novel it was moved from
        val known = parts.links.getNovelLink(novel.id)?.serverNovelId != null
        val joinWorkId = if (known) null else parts.movedFrom(site.family, novel.url)

        return SourceSheet(site.key, site.language, listed, chapters, joinWorkId)
    }

    private suspend fun completeList(novel: Novel, source: Source): Novel? {
        if (novel.chapterListCompleteAt != null) return novel

        parts.sync.await(ChapterSyncInput(novel, source))

        return parts.novels.getNovelById(novel.id).takeIf { it.chapterListCompleteAt != null }
    }

    private companion object {
        const val NO_LIST = "The site list of the novel is not complete"
        const val PERSONAL = "The novel is on a server of the reader"
    }
}
