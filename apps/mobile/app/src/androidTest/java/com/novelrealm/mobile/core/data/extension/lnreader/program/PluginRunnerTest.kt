package com.novelrealm.mobile.core.data.extension.lnreader.program

import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.browser.BrowsedPage
import com.novelrealm.mobile.core.data.extension.lnreader.browser.PluginBrowser
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginHost
import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginStorage
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PluginRunnerTest {

    private val browser = PluginBrowser { address, _ -> BrowsedPage(ok = true, "$address", "<b>Built</b>", "Page") }
    private val count = AtomicInteger()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val runner = runner()

    private fun runner(patience: Duration = 30.seconds): PluginRunner {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val client = OkHttpClient.Builder().addInterceptor(::site).build()

        return PluginRunner({ name -> assets.open("lnreader/$name").bufferedReader().use { it.readText() } },
            PluginHost(client, SiteChecks(emptyList(), CoroutineScope(Dispatchers.Default)), browser), patience)
    }

    /** A program whose source is [declared], under a name of its own. */
    private fun program(declared: String) =
        PluginProgram("test-${count.incrementAndGet()}", PluginStorage()) { "exports.default = { $declared };" }

    private fun read(program: PluginProgram): String =
        runBlocking { runner.run(program, PluginCall("chapter", "/one")).data }

    /** What [body] answers as the text of a chapter at `/one`. */
    private fun read(body: String): String = read(program("parseChapter: async function (path) { $body }"))

    // The site tells what it was asked, but for a page that is a check, one that nothing reaches, and one that answers
    // the second time only.
    private fun site(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath

        if (path == "/lost" || path == "/second" && asked.add(path)) throw IOException("Lost")

        val sent = request.body?.let { Buffer().also(it::writeTo).readUtf8() }.orEmpty()
        val code = when {
            path == "/check" -> 403
            path == "/optional" -> 404
            path == "/busy" || path == "/later" && asked.add(path) -> 503
            else -> 200
        }

        val isCheck = code == 403
        val body = if (isCheck) "<html><head><title>Just a moment...</title></head></html>"
        else listOf(request.method, path, request.header("X-Own"), sent).joinToString(" ")

        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("")
            .code(code).apply { if (isCheck) header("cf-mitigated", "challenge") }
            .body(body.toResponseBody()).build()
    }

    @Test
    fun anEncryptedChapterOpensWithTheKeyOfItsSite() {
        assertEquals("$SECRET true true", read("""
            const { gcm } = require('@libs/aes');
            const hexToBytes = hex => Uint8Array.from(hex.match(/../g), octet => parseInt(octet, 16));
            const bytesToHex = octets => Array.from(octets, octet => octet.toString(16).padStart(2, '0')).join('');
            const ask = aad => gcm(hexToBytes('$KEY'), hexToBytes('$NONCE'), aad && hexToBytes(aad));
            const text = bytesToHex(ask('$AAD').decrypt(hexToBytes('$SEALED')));
            const again = bytesToHex(ask('$AAD').encrypt(hexToBytes(text))) === '$SEALED';
            let isRefused = false;
            try { ask().decrypt(hexToBytes('$SEALED')); } catch { isRefused = true; }
            return [text, again, isRefused].join(' ');
        """))
    }

    @Test
    fun whatAProgramKeepsForATimeIsForgottenAfterIt() {
        assertEquals("kept undefined forever", read("""
            const { storage } = require('@libs/storage');
            storage.set('long', 'kept', Date.now() + 60000);
            storage.set('short', 'lost', new Date(Date.now() - 1));
            storage.set('plain', 'forever');
            return ['long', 'short', 'plain'].map(key => String(storage.get(key))).join(' ');
        """))
    }

    @Test
    fun theProgramsDoNotSeeWhatTheOthersKeep() {
        val declared = """count: 0, parseChapter: function () {
            const { storage } = require('@libs/storage');
            storage.set('reads', (storage.get('reads') || 0) + 1);
            return ++this.count + '/' + storage.get('reads');
        }"""
        val first = program(declared)

        assertEquals(listOf("1/1", "2/2"), List(2) { read(first) })
        assertEquals("1/1", read(program(declared)))

        runner.close(first)

        assertEquals("1/3", read(first))
    }

    @Test
    fun theLibrariesAnswerAsTheyDoInLnReader() {
        assertEquals("Two|March 2, 2026|%D2%BB|4", read("""
            const page = require('cheerio').load('<ul><li>One</li><li class="on">Two</li></ul>');
            const { Parser } = require('htmlparser2');
            let seen = 0;
            const parser = new Parser({ onopentag() { seen++; } });
            parser.write('<ul><li>One<li>Two<br></ul>'); parser.end();
            return [page('li.on:contains("Two")').text(), require('dayjs')('2026-03-02').format('LL'),
                require('urlencode').encode('一', 'gbk'), seen].join('|');
        """))
    }

    @Test
    fun aLongPageReadsAsCheerioReadsItItself() {
        assertEquals("true 4000 Chapter 4000 true", read("""
            const { load } = require('cheerio');
            const rows = Array.from({ length: 4000 }, (_, at) => `<li><a href="/c/${'$'}{at + 1}">Chapter ${'$'}{at + 1}</a>\r\n`);
            const html = '<!doctype html><title>Moon</title><noscript><b>Off</b></noscript><ul>' + rows.join('') + '</ul>';
            const page = load(html), own = load(html, {});
            const chapters = page('li a[href^="/c/"]');
            return [html.length > 100000, chapters.length, chapters.last().text(), page.html() === own.html()].join(' ');
        """))
    }

    @Test
    fun namesAreSortedAsThePhoneSortsThem() {
        assertEquals("A Simple Survey,Absolute Duo,Éden,Zero", read(
            "return ['Zero', 'Éden', 'Absolute Duo', 'A Simple Survey'].sort((a, b) => a.localeCompare(b)).join();"))
    }

    @Test
    fun aRequestGoesOutWithTheHeadersOfTheProgram() {
        assertEquals("200 POST /list mine a=b+c", read("""
            const answer = await require('@libs/fetch').fetchApi('https://site.test/list', {
                method: 'POST', headers: { 'X-Own': 'mine' }, body: new URLSearchParams({ a: 'b c' })
            });
            return answer.status + ' ' + await answer.text();
        """))
    }

    @Test
    fun anErrorOfTheProgramComesInTheWordsOfItsAuthor() {
        val error = assertThrows(ExtensionException::class.java) { read("throw new Error('Log in on the site first');") }

        assertEquals("Log in on the site first", error.message)
    }

    @Test
    fun aPageOnlyABrowserBuildsComesFromTheHiddenOneWhenItIsOfTheSite() {
        val body = """const browse = require('@libs/fetch').fetchViaWebview;
            const other = await browse('https://other.test/a').catch(error => 'refused');
            return (await browse('https://site.test/a')).html + ' ' + other;"""

        assertEquals("<b>Built</b> refused",
            read(program("site: 'https://site.test/', parseChapter: async function () { $body }")))
    }

    @Test
    fun aCheckOfTheSiteIsToldEvenWhenTheProgramHidesIt() {
        assertThrows(BrowserCheckException::class.java) {
            read("return (await require('@libs/fetch').fetchText('https://site.test/check')) && '';")
        }
    }

    @Test
    fun aLostConnectionIsNotTakenForAnErrorOfTheProgram() {
        val error = assertThrows(IOException::class.java) { read("""
            const page = await require('@libs/fetch').fetchApi('https://site.test/lost').catch(() => null);
            return page.text();
        """) }

        assertEquals("Lost", error.message)
    }

    @Test
    fun aChapterWhoseRequestWasLostIsNotReadAsTheWordsPutInItsPlace() {
        val error = assertThrows(IOException::class.java) { read("""
            const text = await require('@libs/fetch').fetchText('https://site.test/lost');
            return '<h1>Chapter 1</h1>' + (text || '<p>Not available</p>');
        """) }

        assertEquals("Lost", error.message)
    }

    @Test
    fun aRequestThatAnswersWhenItIsAskedAgainGivesTheChapter() {
        assertEquals("/second", read("""
            const ask = () => require('@libs/fetch').fetchText('https://site.test/second');
            return (await ask() || await ask()).split(' ')[1];
        """))
    }

    @Test
    fun aLostRequestCannotShortenTheChapterList() {
        val source = program("""
            async parseNovel() {
                await require('@libs/fetch').fetchText('https://site.test/lost');
                return { chapters: [{ path: 'kept' }] };
            }
        """)

        val error = assertThrows(IOException::class.java) { runBlocking { runner.run(source, PluginCall("novel")) } }

        assertEquals("Lost", error.message)
    }

    @Test
    fun aServerErrorCannotShortenAPageOrStandInForChapterText() {
        val source = program("""
            async parsePage() {
                await require('@libs/fetch').fetchText('https://site.test/busy');
                await require('@libs/fetch').fetchText('https://site.test/optional');
                return { chapters: [{ path: 'kept' }] };
            },
            async parseChapter() {
                return await require('@libs/fetch').fetchText('https://site.test/busy') || 'Not available';
            }
        """)

        val page = assertThrows(HttpException::class.java) { runBlocking { runner.run(source, PluginCall("page")) } }
        val chapter = assertThrows(HttpException::class.java) { read(source) }

        assertEquals(503, page.code)
        assertEquals(503, chapter.code)
    }

    @Test
    fun anOptionalPageAndARecoveredServerErrorLeaveTheChapterWhole() {
        assertEquals("/later", read("""
            const { fetchText } = require('@libs/fetch');
            await fetchText('https://site.test/optional');
            const ask = () => fetchText('https://site.test/later');
            return (await ask() || await ask()).split(' ')[1];
        """))
    }

    @Test
    fun aProgramThatNeverEndsIsStoppedAndItsNextCallAnswers() {
        val patient = runner(patience = 1.seconds)
        val program = program("parseChapter(path) { while (path === 'loop'); return path; }")

        assertThrows(ExtensionException::class.java) {
            runBlocking { patient.run(program, PluginCall("chapter", "loop")) }
        }

        assertEquals("/one", runBlocking { patient.run(program, PluginCall("chapter", "/one")).data })
    }

    @Test
    fun aProgramCannotKeepItsCallOpenByStartingTimers() {
        val waiting = program("async parseChapter() { await new Promise(done => setTimeout(done, 4000)); return 'Late'; }")

        assertThrows(ExtensionException::class.java) { runBlocking { runner(1.seconds).run(waiting, PluginCall("chapter")) } }
    }

    @Test
    fun manyProgramsRunOneAfterTheOtherInTheRoomThereIs() {
        val programs = List(40) { index ->
            PluginProgram("book-$index", PluginStorage()) { "exports.default = { parseChapter: () => '$index' };" }
        }

        assertEquals(List(40) { "$it" }, programs.map(::read))
        assertEquals("0", read(programs.first()))
    }

    // The fourth case of the paper that specifies GCM, its text and its tag in one.
    private companion object {
        const val KEY = "feffe9928665731c6d6a8f9467308308"
        const val NONCE = "cafebabefacedbaddecaf888"
        const val AAD = "feedfacedeadbeeffeedfacedeadbeefabaddad2"
        const val SECRET = "d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a72" +
            "1c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39"
        const val SEALED = "42831ec2217774244b7221b784d0d49ce3aa212f2c02a4e035c17e2329aca12e" +
            "21d514b25466931c7d8f6a5aac84aa051ba30b396a0aac973d58e0915bc94fbc3221a5db94fae95ae7121a47"
    }
}
