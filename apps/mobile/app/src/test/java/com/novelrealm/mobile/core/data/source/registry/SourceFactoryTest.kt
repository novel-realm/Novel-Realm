package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.lightnovelwp.LightNovelWp
import com.novelrealm.mobile.core.data.source.madara.Madara
import com.novelrealm.mobile.core.data.source.madara.MadaraNoAjax
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import com.novelrealm.mobile.core.data.source.themeFile
import com.novelrealm.mobile.core.data.source.themedSite
import com.novelrealm.mobile.core.data.source.wattpad.WattpadSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val THEMES = listOf(themeFile("madara"), themeFile("lightnovelwp"))

class SourceFactoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val factory by lazy { SourceFactory(OkHttpClient(), folder.root, CoroutineScope(Job())) }

    @Test
    fun aSiteThatNamesAClassIsBuiltByIt() {
        val site = themedSite("madara", "https://chikari.test").copy(kotlin = "Chikari", theme = null)

        assertTrue(factory.create(site, THEMES) is ChikariSource)
    }

    @Test
    fun aSiteOfWattpadIsBuiltInItsLanguageAndOneInALanguageTheClassLacksHasNone() {
        val wattpad = themedSite("madara", "https://www.wattpad.com").copy(kotlin = "Wattpad", theme = null)

        assertTrue(factory.create(wattpad.copy(language = "fr"), THEMES) is WattpadSource)
        assertNull(factory.create(wattpad.copy(language = "xx"), THEMES))
    }

    // The budget of a host is shared by every client of the sites, so the declared limits go to the registry of hosts.
    @Test
    fun theRateLimitsASourceDeclaresBecomeTheBudgetsOfItsHosts() {
        val budgets = mutableListOf<Pair<String, RateLimit>>()
        val registering = SourceFactory(OkHttpClient(), folder.root, CoroutineScope(Job()), budgets = { host, budget ->
            budgets += host to budget
        })

        val limited = themedSite("madara", "https://madara.test",
            """{"network": {"rateLimit": [{"permits": 3, "periodSeconds": 2.0, "intervalMillis": 400},
                {"permits": 9, "exceptPathPrefix": ["/images"]}]}}""").copy(mirrors = listOf("https://mirror.test"))

        registering.create(limited, THEMES)
        registering.create(themedSite("madara", "https://chikari.test").copy(kotlin = "Chikari", theme = null), THEMES)

        val declared = listOf(RateLimit(3, 2.seconds), RateLimit(1, 400.milliseconds),
            RateLimit(9, 1.seconds, sparedPaths = listOf("/images")))
        val chikari = listOf(RateLimit(3, 1.seconds))

        assertEquals(declared.map { "madara.test" to it } + declared.map { "mirror.test" to it } +
            chikari.map { "chikari.test" to it }, budgets)
    }

    @Test
    fun aSiteOfMadaraUsesItsAjaxOrItsArchivePages() {
        val archive = themedSite("madara", "https://madara.test", """{"catalogue": {"mode": "html"}}""")

        val ajax = factory.create(themedSite("madara", "https://madara.test"), THEMES)
        val html = factory.create(archive, THEMES)

        assertTrue(ajax is Madara)
        assertTrue(html is MadaraNoAjax)
    }

    @Test
    fun aSiteOfLightnovelwpIsBuiltByItsEngine() {
        assertTrue(factory.create(themedSite("lightnovelwp", "https://lnwp.test"), THEMES) is LightNovelWp)
    }

    @Test
    fun aSiteWhoseThemeIsMissingOrHasNoEngineHasNoSource() {
        val unknown = themeFile("madara").let { it.copy(key = "future", engine = it.engine.copy(kind = "future")) }

        assertNull(factory.create(themedSite("madara", "https://madara.test"), emptyList()))
        assertNull(factory.create(themedSite("future", "https://future.test"), listOf(unknown)))
        assertFalse(readsSite(themedSite("madara", "https://madara.test"), theme = null))
        assertFalse(readsSite(themedSite("future", "https://future.test"), unknown))
    }

    @Test
    fun aBuildReadsTheSitesOfItsClassesAndOfItsEnginesOnly() {
        val classed = themedSite("madara", "https://chikari.test").copy(kotlin = "Chikari", theme = null)

        assertTrue(readsSite(classed, theme = null))
        assertTrue(readsSite(themedSite("madara", "https://madara.test"), themeFile("madara")))
        assertFalse(readsSite(classed.copy(kotlin = "Future"), theme = null))
    }

    @Test
    fun aSiteWhoseSettingsDoNotReadHasNoSource() {
        val badSelector = """{"content": {"bodySelectors": ["div["]}}"""
        val badValue = """{"catalogue": {"pageSize": "twenty"}}"""

        assertNull(factory.create(themedSite("madara", "https://madara.test", badSelector), THEMES))
        assertNull(factory.create(themedSite("madara", "https://madara.test", badValue), THEMES))
    }

    // A value that only fails once the source runs, such as a zone or a rate limit, must not take the app down.
    @Test
    fun aSiteWhoseValuesFailWhenItsSourceIsBuiltHasNoSource() {
        val badZone = """{"chapters": {"date": {"zone": "Asia/Kolkatta"}}}"""
        val noPermit = """{"network": {"rateLimit": [{"permits": 0}]}}"""
        val noPeriod = """{"network": {"rateLimit": [{"permits": 2, "periodSeconds": 0}]}}"""
        val failed = mutableListOf<Throwable>()
        val factory = SourceFactory(
            OkHttpClient(),
            folder.root,
            CoroutineScope(Job()),
            failures = { _, cause -> failed += cause },
        )

        assertNull(factory.create(themedSite("madara", "https://madara.test", badZone), THEMES))
        assertNull(factory.create(themedSite("lightnovelwp", "https://lnwp.test", noPermit), THEMES))
        assertNull(factory.create(themedSite("madara", "https://madara.test", noPeriod), THEMES))
        assertEquals(3, failed.size)
    }

    // keiyoushi's site of a multisrc theme: a subclass of the engine, with the values of the theme and of its file.
    @Test
    fun aSiteThatNamesAClassBesideItsThemeIsBuiltByThatSubclassOfItsEngine() {
        val themed = SourceFactory(
            OkHttpClient(),
            folder.root,
            CoroutineScope(Job()),
            themedSources = mapOf("Requiem" to ThemedSource("lightnovelwp", ::RequiemSource)),
        )

        val requiem = themed.create(themedSite("lightnovelwp", "https://lnwp.test").copy(kotlin = "Requiem"), THEMES)

        assertTrue(requiem is RequiemSource)
    }

    @Test
    fun aClassBesideAThemeItDoesNotExtendOrThatThisBuildLacksHasNoSource() {
        val themed = SourceFactory(
            OkHttpClient(),
            folder.root,
            CoroutineScope(Job()),
            themedSources = mapOf("Requiem" to ThemedSource("lightnovelwp", ::RequiemSource)),
        )

        assertNull(themed.create(themedSite("madara", "https://madara.test").copy(kotlin = "Requiem"), THEMES))
        assertNull(themed.create(themedSite("madara", "https://madara.test").copy(kotlin = "Future"), THEMES))
    }
}

/** A site class of lightnovelwp, as a keiyoushi site of MangaThemesia is. */
private class RequiemSource(settings: ThemeSettings, network: OkHttpClient, cache: FilterDataCache) :
    LightNovelWp(settings, network, cache)
