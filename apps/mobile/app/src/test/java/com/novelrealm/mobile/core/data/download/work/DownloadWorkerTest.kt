package com.novelrealm.mobile.core.data.download.work

import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.files.DownloadProvider
import com.novelrealm.mobile.core.data.download.files.DownloadSpaceCheck
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadProblem
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.sitenetwork.sites.SiteRateLimitedException
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The work of a download, from the site's answer to the file and the cache, and the queue the worker runs. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadWorkerTest {

    private suspend fun TestScope.bed() = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))

    private suspend fun DownloadTestbed.oneDownload(): Download {
        val (novel, chapters) = novelWithChapters(1)

        return Download(source, novel, chapters.single())
    }

    @Test
    fun theTextIsWrittenExactlyAsTheSiteReturnedItThroughATemporaryFile() = runTest {
        val bed = bed()
        val download = bed.oneDownload()
        val text = "  Line one$CR$LF${LF}${TAB}Line two$NBSP "
        val file = bed.fileOf(download.novel, download.chapter)
        val partial = File(file.path + DownloadProvider.TMP_SUFFIX)

        partial.parentFile.mkdirs()
        partial.writeText("What a crash left")
        bed.source.answer = { text }
        bed.writer.downloadChapter(download)

        assertEquals(text, file.readText())
        assertFalse(partial.exists())
        assertEquals(Download.State.DOWNLOADED, download.status)
        assertTrue(bed.cache.isChapterDownloaded(download.chapter.url, download.novel))
    }

    @Test
    fun aDownloadIsUnattended() = runTest {
        val bed = bed()
        val download = bed.oneDownload()

        bed.source.answer = { "${currentCoroutineContext()[Unattended.Key] != null}" }
        bed.writer.downloadChapter(download)

        assertEquals("true", bed.fileOf(download.novel, download.chapter).readText())
    }

    @Test
    fun aFailingSiteIsAskedAgainAfterTwoThenFourSeconds() = runTest {
        val bed = bed()
        val download = bed.oneDownload()
        var failures = 2

        bed.source.answer = { if (failures-- > 0) throw IOException("Reset") else "Text" }
        bed.writer.downloadChapter(download)

        assertEquals(3, bed.source.requests.size)
        assertEquals(6_000L, currentTime)
        assertEquals(Download.State.DOWNLOADED, download.status)
    }

    @Test
    fun aSiteThatFailsThreeTimesFailsTheChapter() = runTest {
        val bed = bed()
        val download = bed.oneDownload()

        bed.source.answer = { throw IOException("Reset") }
        bed.writer.downloadChapter(download)

        assertEquals(3, bed.source.requests.size)
        assertEquals(Download.State.ERROR, download.status)
        assertEquals(listOf(DownloadProblem.UNKNOWN), bed.notifier.errors.map { it.problem })
    }

    @Test
    fun aShortRetryAfterIsWaitedWithinTheRun() = runTest {
        val bed = bed()
        val download = bed.oneDownload()
        var limited = true

        bed.source.answer = {
            if (limited) {
                limited = false

                throw SiteRateLimitedException("https://www.royalroad.com/fiction/1", 5.seconds)
            }

            "Text"
        }

        bed.writer.downloadChapter(download)

        assertEquals(5_000L, currentTime)
        assertEquals(Download.State.DOWNLOADED, download.status)
        assertEquals(Download.NO_WAIT, download.waitsUntil)
    }

    @Test
    fun aLongRetryAfterHoldsTheChapterUntilItEndsInsteadOfFailingIt() = runTest {
        val bed = bed()
        val download = bed.oneDownload()

        bed.source.answer = { throw SiteRateLimitedException("https://www.royalroad.com/fiction/1", 60.seconds) }
        bed.writer.downloadChapter(download)

        assertEquals(1, bed.source.requests.size)
        assertEquals(Download.State.QUEUE, download.status)
        assertEquals(bed.now + 60_000L, download.waitsUntil)
        assertTrue(bed.notifier.errors.isEmpty())
    }

    @Test
    fun aLockedChapterFailsAtOnceWithTheSiteFailure() = runTest {
        val bed = bed()
        val download = bed.oneDownload()

        bed.source.answer = { throw ChapterTextException.Locked(it.url) }
        bed.writer.downloadChapter(download)

        assertEquals(1, bed.source.requests.size)
        assertEquals(Download.State.ERROR, download.status)
        assertEquals(SiteFailure.LOCKED.code, download.failure)
        assertEquals(listOf(DownloadProblem.SITE), bed.notifier.errors.map { it.problem })
    }

    @Test
    fun lessThanTwoHundredMegabytesLeftFailsTheChapterBeforeTheSiteIsAsked() = runTest {
        val bed = bed()
        val download = bed.oneDownload()

        bed.meter.available = DownloadSpaceCheck.MIN_DISK_SPACE - 1
        bed.writer.downloadChapter(download)

        assertTrue(bed.source.requests.isEmpty())
        assertEquals(Download.State.ERROR, download.status)
        assertEquals(listOf(DownloadProblem.NO_SPACE), bed.notifier.errors.map { it.problem })
    }

    @Test
    fun theWorkerDownloadsTheWholeQueueAndEmptiesTheStoredOne() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(20)

        bed.manager.downloadChapters(novel, chapters)
        advanceTimeBy(2.minutes)
        runCurrent()

        assertTrue(chapters.all { bed.fileOf(novel, it).isFile })
        assertTrue(bed.manager.queueState.value.isEmpty())
        assertTrue(bed.store.restore().isEmpty())
        assertEquals(1, bed.work.starts)
        assertEquals(1, bed.notifier.completed)
    }

    @Test
    fun aHeldSiteIsAskedAgainOnceItsPauseEnds() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(1)
        var limited = true

        bed.source.answer = {
            if (limited) {
                limited = false

                throw SiteRateLimitedException("https://www.royalroad.com/fiction/1", 60.seconds)
            }

            "Text"
        }

        bed.manager.downloadChapters(novel, chapters)
        advanceTimeBy(59.seconds)
        runCurrent()

        assertEquals(1, bed.source.requests.size)
        assertEquals(Download.State.QUEUE, bed.manager.queueState.value.single().status)

        advanceTimeBy(2.seconds)
        runCurrent()

        assertEquals(2, bed.source.requests.size)
        assertTrue(bed.fileOf(novel, chapters.single()).isFile)
    }

    @Test
    fun aPauseKeepsTheQueueForTheNextStart() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        bed.source.answer = { awaitCancellation() }
        bed.manager.downloadChapters(novel, chapters)
        runCurrent()

        assertEquals(Download.State.DOWNLOADING, bed.manager.queueState.value.first().status)

        bed.manager.pauseDownloads()

        assertEquals(3, bed.manager.queueState.value.size)
        assertTrue(bed.manager.queueState.value.all { it.status == Download.State.QUEUE })
        assertEquals(3, bed.store.restore().size)
        assertEquals(1, bed.notifier.paused)
    }

    @Test
    fun anAnswerTheSourceCannotReadFailsItsChapterAloneAndTheQueueGoesOn() = runTest {
        val bed = bed()
        val (novel, chapters) = bed.novelWithChapters(3)

        bed.source.answer = {
            require(it.url != chapters[1].url) { "No JSON" }

            "Text"
        }

        bed.manager.downloadChapters(novel, chapters)
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals(listOf(true, false, true), chapters.map { bed.fileOf(novel, it).isFile })
        assertEquals(chapters[1].id to Download.State.ERROR,
            bed.manager.queueState.value.single().let { it.chapter.id to it.status })
    }

    private companion object {
        const val CR = '\r'
        const val LF = '\n'
        const val TAB = '\t'
        const val NBSP = '\u00a0'
    }
}
