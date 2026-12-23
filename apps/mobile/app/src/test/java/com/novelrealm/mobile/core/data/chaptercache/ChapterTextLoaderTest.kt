package com.novelrealm.mobile.core.data.chaptercache

import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.feature.reader.chapter.TextSource
import com.novelrealm.mobile.feature.reader.chapter.siteText
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FAMILY = "royalroad"
private const val NOVEL_URL = "/fiction/1"

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterTextLoaderTest {

    private val folder: File = Files.createTempDirectory("texts").toFile()
    private val source = TextSource()
    private val downloads = DownloadedTexts(File(folder, "downloads"))
    private var sourceListed = true

    private fun request(url: String) =
        TextRequest(CachedChapter(FAMILY, url), NOVEL_URL, sourceId = 1, remote = SChapter(url, url))

    private fun TestScope.loader(): Pair<ChapterTextLoader, ChapterCache> {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val cache = ChapterCache(CacheFolders(File(folder, "entries"), File(folder, "indexes")), backgroundScope,
            dispatcher)

        return ChapterTextLoader(downloads, cache, { source.takeIf { sourceListed } }, dispatcher) to cache
    }

    @Test
    fun aDownloadedChapterIsReadFromItsFileWithoutAskingTheSite() = runTest {
        val (loader, _) = loader()
        val file = downloads.file(CachedChapter(FAMILY, "/c/1"), NOVEL_URL).apply { parentFile?.mkdirs() }

        file.writeText("Downloaded text.")

        assertEquals("Downloaded text.", loader.load(request("/c/1")))
        assertTrue(loader.isDownloaded(request("/c/1")))
        assertEquals(emptyList<String>(), source.read)
    }

    @Test
    fun aChapterReadOnlineIsAskedOfItsSiteOnceThenReadFromTheCache() = runTest {
        val (loader, cache) = loader()

        assertEquals(siteText("/c/1"), loader.load(request("/c/1")))
        runCurrent()
        assertEquals(siteText("/c/1"), cache.getText(CachedChapter(FAMILY, "/c/1")))

        val (reopened, _) = loader()

        assertEquals(siteText("/c/1"), reopened.load(request("/c/1")))
        assertEquals(listOf("/c/1"), source.read)
        assertFalse(reopened.isDownloaded(request("/c/1")))
    }

    @Test
    fun aDownloadComesBeforeTheCacheAndTheMemoryBeforeBoth() = runTest {
        val (loader, cache) = loader()

        cache.putText(CachedChapter(FAMILY, "/c/1"), "Cached text.")

        val file = downloads.file(CachedChapter(FAMILY, "/c/1"), NOVEL_URL).apply { parentFile?.mkdirs() }

        file.writeText("Downloaded.")

        assertEquals("Downloaded.", loader.load(request("/c/1")))

        file.writeText("Replaced since.")

        assertEquals("Downloaded.", loader.load(request("/c/1")))
        assertEquals("Downloaded.", loader.peek(request("/c/1")))
    }

    @Test
    fun theMemoryKeepsTheThreeTextsReadLast() = runTest {
        val (loader, _) = loader()

        listOf("/c/1", "/c/2", "/c/3", "/c/4").forEach { loader.load(request(it)) }

        assertNull(loader.peek(request("/c/1")))
        assertEquals(siteText("/c/4"), loader.peek(request("/c/4")))
        assertEquals(siteText("/c/2"), loader.peek(request("/c/2")))
    }

    @Test
    fun aFailureOfTheSiteIsThrownAndNothingIsKept() = runTest {
        val (loader, cache) = loader()

        source.failure = IOException("down")

        val failure = runCatching { loader.load(request("/c/1")) }.exceptionOrNull()

        runCurrent()
        assertTrue(failure is IOException)
        assertNull(cache.getText(CachedChapter(FAMILY, "/c/1")))
        assertNull(loader.peek(request("/c/1")))
    }

    @Test
    fun aSiteTheIndexNoLongerListsStillOpensItsDownloads() = runTest {
        val (loader, _) = loader()

        sourceListed = false
        downloads.file(CachedChapter(FAMILY, "/c/1"), NOVEL_URL).apply { parentFile?.mkdirs() }.writeText("Kept.")

        val failure = runCatching { loader.load(request("/c/2")) }.exceptionOrNull()

        assertEquals("Kept.", loader.load(request("/c/1")))
        assertTrue(failure is MissingSourceException)
    }
}
