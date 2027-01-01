package com.novelrealm.mobile.core.data.extension.lnreader.engine

import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.engine.ExtensionPlace
import com.novelrealm.mobile.core.data.extension.lnreader.browser.BrowsedPage
import com.novelrealm.mobile.core.data.extension.lnreader.browser.PluginBrowser
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginHost
import com.novelrealm.mobile.core.data.source.filter.Filter
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.setting.ConfigurableSource
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val PROGRAM = """
    const { storage } = require('@libs/storage');
    const { NovelStatus } = require('@libs/novelStatus');
    const chapters = (from, to) => Array.from({ length: to - from + 1 }, (_, index) =>
        ({ name: 'Chapter ' + (from + index), path: 'moon/' + (from + index), releaseTime: '2026-03-0' + (index + 1) }));
    exports.default = {
        id: 'lumiere', site: storage.get('url') || 'https://lumiere.test/',
        imageRequestInit: { headers: { Referer: 'https://lumiere.test/' } },
        filters: { order: { type: 'Picker', label: 'Order', value: '', options:
            [{ label: 'Any', value: '' }, { label: 'Newest', value: 'new' }] } },
        pluginSettings: { url: { label: 'Address', value: 'https://lumiere.test/' } },
        async popularNovels(page, { showLatestNovels, filters }) {
            return page > 2 ? [] : [{ name: [showLatestNovels, filters.order.value, page].join(' '), path: 'p' + page }];
        },
        async searchNovels(words, page) { return [{ name: words, path: 'found' }]; },
        async parseNovel(path) {
            return { path, name: 'Moon', status: NovelStatus.Completed, genres: 'Drama,Magic', totalPages: 2,
                chapters: chapters(1, 2) };
        },
        async parsePage(path, page) { return { chapters: chapters(3, 4) }; },
        async parseChapter(path) { return '<p>Read at ' + this.site + path + '</p>'; },
        resolveUrl: (path, isNovel) => 'https://lumiere.test/' + (isNovel ? 'novel/' : 'read/') + path
    };
"""

class LnReaderEngineTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val folder = TemporaryFolder(context.cacheDir)

    private val reading = CompletableDeferred<Unit>()
    private val resume = CompletableDeferred<Unit>()

    private val engine = LnReaderEngine(
        { name -> context.assets.open("lnreader/$name").bufferedReader().use { it.readText() } },
        PluginHost(OkHttpClient(), SiteChecks(emptyList(), CoroutineScope(Dispatchers.Default)),
            PluginBrowser { url, _ ->
                reading.complete(Unit)
                resume.await()

                BrowsedPage(true, url.toString(), "Read", "Title")
            }),
    )

    private val offer = ExtensionOffer("lumiere", "Lumiere", "en", "1.0.0", "https://files.test/lumiere.js")

    private fun installed(code: String = PROGRAM): HttpSource = runBlocking {
        val facts = engine.open(offer, code)
        val file = folder.root.resolve("lumiere.js").apply { writeText(code) }

        engine.sources(ExtensionPlace("lnreader:lumiere", offer, folder.root, file, facts)).single()
    }

    private fun HttpSource.chapter(path: String) = runBlocking { getChapterText(SChapter(url = path, name = path)) }

    @Test
    fun aFileThatIsNotTheExtensionOfTheListIsRefused() {
        val error = assertThrows(ExtensionException::class.java) { installed(PROGRAM.replace("'lumiere'", "'other'")) }

        assertTrue(error.message.orEmpty(), "other" in error.message.orEmpty())
    }

    @Test
    fun aProgramThatFailsAsItStartsSaysWhy() {
        val error = assertThrows(ExtensionException::class.java) { installed("throw new Error('Made for a newer app');") }

        assertEquals("Made for a newer app", error.message)
    }

    @Test
    fun anInstallationCancelledByTheCallerIsNotAProgramThatFailedToStart() = runBlocking {
        val started = withTimeoutOrNull(250.milliseconds) {
            engine.open(offer, "setTimeout(() => {}, 5000); $PROGRAM")
        }

        assertNull(started)
    }

    @Test
    fun theListsOfTheSiteFollowItsPagesAndTheFiltersOfTheMember() = runBlocking {
        val source = installed()
        val filters = source.getFilterList()

        filters.filterIsInstance<Filter.Select<*>>().single().state = 1

        val pages = List(3) { source.getPopularNovel(it + 1) }

        assertEquals(listOf("false  1", "false  2"), pages.flatMap { it.novels }.map(SNovel::title))
        assertEquals(listOf(true, true, false), pages.map { it.hasNextPage })
        assertEquals("true  1", source.getLatestUpdates(1).novels.single().title)
        assertEquals("false new 1", source.getSearchNovel(1, "", filters).novels.single().title)
        assertEquals("moon", source.getSearchNovel(1, "moon", FilterList()).novels.single().title)
    }

    @Test
    fun aNovelComesWithTheChaptersOfEachOfItsPages() = runBlocking {
        val source = installed()
        val found = SNovel(url = "moon", title = "Moon")
        val update = source.getNovelUpdate(found, emptyList(), fetchDetails = true, fetchChapters = true)
        val novel = update.novel()
        val chapters = update.chapters()

        assertEquals(SNovel.Status.COMPLETED to listOf("Drama", "Magic"), novel.status to novel.genres)
        assertEquals(listOf("moon/4", "moon/3", "moon/2", "moon/1"), chapters.map(SChapter::url))
        assertEquals("https://lumiere.test/novel/moon", source.getNovelUrl(novel))
        assertEquals("https://lumiere.test/read/moon/4", source.getChapterUrl(chapters.first()))
        assertEquals(listOf(2, 2), source.getChapterPages(found).toList().map { it.size })
    }

    @Test
    fun aPathGivenAsZeroIdentifiesANovelAndItsChapter() = runBlocking {
        val source = installed("""
            exports.default = {
                id: 'lumiere', site: 'https://lumiere.test/',
                popularNovels() { return [null, { name: 'Moon', path: 0 }]; },
                parseNovel() { return { chapters: [{ path: null }, { name: 0, path: 0 }] }; }
            };
        """)
        val novel = source.getPopularNovel(1).novels.single()
        val chapter = source.getChapterPages(novel).toList().single().single()

        assertEquals("0", novel.url)
        assertEquals("0" to "0", chapter.name to chapter.url)
    }

    @Test
    fun aRelativeDateIsRelativeToTheCallThatReadIt() = runBlocking {
        val source = installed("""
            exports.default = {
                id: 'lumiere', site: 'https://lumiere.test/',
                parseNovel(path) {
                    Date.now = () => Number(path) * 3600000;
                    return { chapters: [{ path: 'one', releaseTime: '1 hour ago' }] };
                }
            };
        """)
        val times = listOf("2", "3").map { path ->
            source.getChapterPages(SNovel(url = path, title = "Moon")).toList().single().single().dateUpload
        }

        assertEquals(listOf(3600000L, 7200000L), times)
    }

    @Test
    fun aSettingReachesTheProgramAndStaysAfterAnUpdate() {
        val source = installed()

        assertTrue("https://lumiere.test/moon/1" in source.chapter("moon/1"))

        runBlocking { (source as ConfigurableSource).keep(SourceSetting.Text("url", "Address", "http://10.0.0.4/")) }

        assertTrue("http://10.0.0.4/moon/1" in source.chapter("moon/1"))

        engine.release("lnreader:lumiere")

        val updated = installed(PROGRAM.replace("Read at", "Now read at"))

        assertTrue("Now read at http://10.0.0.4/moon/1" in updated.chapter("moon/1"))
    }

    @Test
    fun aChapterAnsweredAfterReinstallationCannotRestoreTheOldSettings() = runBlocking {
        val old = installed(PROGRAM.replace("return '<p>Read", """
            storage.set('url', 'https://old.test/');
            await require('@libs/fetch').fetchViaWebview(this.site);
            return '<p>Read
        """.trim()))
        val chapter = async { old.getChapterText(SChapter(url = "moon/1", name = "One")) }

        reading.await()
        engine.release("lnreader:lumiere")
        folder.root.resolve("storage.json").delete()

        val fresh = installed()

        resume.complete(Unit)
        chapter.await()

        assertTrue("https://lumiere.test/moon/1" in fresh.chapter("moon/1"))
    }

    @Test
    fun theImagesOfTheSiteAreAskedWithTheHeadersItWants() {
        assertEquals("https://lumiere.test/", installed().headers["Referer"])
    }
}
