package com.novelrealm.mobile.core.data.linkreport

import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.link.ChapterLink
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.ServerIds
import com.novelrealm.mobile.core.data.sheetreport.ReportedSheet
import com.novelrealm.mobile.core.data.sheetreport.SourceSheet
import com.novelrealm.mobile.core.data.sheetreport.reportedSheet
import com.novelrealm.mobile.core.data.sheetreport.requests
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.retryAfter
import com.novelrealm.mobile.core.network.safeApiCall
import kotlin.time.Duration

/** What became of a novel in the link lane. */
internal sealed interface LinkOutcome {
    /** The server named the novel and its chapters, or there was nothing left to tell it. */
    data object Linked : LinkOutcome

    /** It goes again later: the network or the site failed, or the server's limits asked for a [wait]. */
    data class Later(val error: String, val wait: Duration? = null) : LinkOutcome

    /** The server refused the sheet: it goes again in a day, and the novel's community surfaces stay off. */
    data class Refused(val error: String) : LinkOutcome

    /** The novel is read from a server of the reader: nothing is told of it, and its community surfaces stay off. */
    data object Personal : LinkOutcome
}

/**
 * Sends a sheet to `POST /api/sheets`, each call of at most two thousand chapters, then writes what the server named:
 * the novel's ids and each reported chapter's id by its address, in one transaction under the novel's lock.
 */
internal class SheetReporter(
    private val api: SheetApi,
    private val links: LinkRepository,
    private val locks: NovelWriteLocks,
) {

    suspend fun report(novelId: Long, sheet: SourceSheet): LinkOutcome {
        val answers = mutableListOf<SheetReportResponse>()

        for (request in sheet.requests()) {
            when (val answer = safeApiCall { api.report(request) }) {
                is ApiResult.Success -> answers += answer.data
                is ApiResult.Error -> return answer.outcome()
            }
        }

        val reported = answers.reportedSheet(sheet.siteKey)

        locks.withLock(novelId) {
            links.saveReport(novelId, ServerIds(reported.novelId, reported.editionId), sheet.chapters.links(reported))
        }

        return LinkOutcome.Linked
    }

    private fun List<Chapter>.links(reported: ReportedSheet): List<ChapterLink> = mapNotNull { chapter ->
        reported.chapterIdOf(chapter.url)?.let { ChapterLink(chapter.id, it, reported.numberOf(chapter.url)?.toLong()) }
    }

    private fun ApiResult.Error.outcome(): LinkOutcome =
        if (isTransient || kind == ApiErrorKind.Decode) LinkOutcome.Later(message, retryAfter)
        else LinkOutcome.Refused(message)
}
