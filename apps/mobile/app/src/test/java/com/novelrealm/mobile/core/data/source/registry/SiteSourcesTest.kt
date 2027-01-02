package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.definition.ThemeDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.madara.Madara
import com.novelrealm.mobile.core.data.source.themeFile
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val CHIKARI = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "chikari",
    name = "Chikari",
    language = "en",
    baseUrl = "https://chikari.moe",
    kotlin = "Chikari",
)

private val MADARA_SITE = CHIKARI.copy(key = "themed", name = "Themed", kotlin = null, theme = "madara")

private val MADARA = themeFile("madara")

/** The attempts at a race between the threads that ask for one site. */
private const val ROUNDS = 20

private fun catalogOf(vararg sites: SiteDefinition, themes: List<ThemeDefinition> = emptyList()) =
    ExtensionCatalog(1, SiteUserAgent.BUILT_IN_CHROME_FLOOR, themes, sites.toList(), emptyList())

class SiteSourcesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val catalog = MutableStateFlow(catalogOf(CHIKARI, MADARA_SITE))
    private val added = MutableStateFlow(emptySet<String>())

    private fun sites(scope: CoroutineScope) =
        SiteSources(catalog, added, SourceFactory(OkHttpClient(), folder.root, scope), scope)

    @Test
    fun onlyTheExtensionsTheMemberAddedHaveASource() = runTest {
        val sites = sites(backgroundScope)

        runCurrent()

        val before = sites.getCatalogueSources()

        added.value = setOf("chikari")
        runCurrent()

        val source = sites.getCatalogueSources().single()

        assertEquals(emptyList<Any>(), before)
        assertTrue(source is ChikariSource)
        assertSame(source, sites.get(source.id))
    }

    @Test
    fun eachSiteTheMemberAddedIsToldToTheStubsSoItsNameOutlivesItsFile() = runTest {
        val told = mutableListOf<String>()

        SiteSources(catalog, added, SourceFactory(OkHttpClient(), folder.root, backgroundScope), backgroundScope) {
            told += it.name
        }

        added.value = setOf("chikari")
        runCurrent()

        assertEquals(listOf("Chikari"), told.distinct())
    }

    @Test
    fun aSourceOutlivesARefreshThatLeftItsFileAsItWas() = runTest {
        val sites = sites(backgroundScope)

        added.value = setOf("chikari")
        runCurrent()

        val first = sites.getCatalogueSources().single()

        catalog.value = catalogOf(CHIKARI).copy(revision = 2)
        runCurrent()

        val kept = sites.getCatalogueSources().single()

        catalog.value = catalogOf(CHIKARI.copy(revision = 2))
        runCurrent()

        assertSame(first, kept)
        assertNotSame(first, sites.getCatalogueSources().single())
    }

    @Test
    fun aSiteWhoseThemeFileIsMissingHasNoSource() = runTest {
        val sites = sites(backgroundScope)

        added.value = setOf("themed")
        runCurrent()

        assertEquals(emptyMap<Long, Any>(), sites.sources.value)
    }

    @Test
    fun aSiteOfAThemeIsBuiltByTheEngineOfItsTheme() = runTest {
        val sites = sites(backgroundScope)

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA))
        added.value = setOf("themed")
        runCurrent()

        assertTrue(sites.getCatalogueSources().single() is Madara)
    }

    @Test
    fun aChangedThemeRebuildsTheSourcesOfItsSites() = runTest {
        val sites = sites(backgroundScope)

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA))
        added.value = setOf("themed")
        runCurrent()

        val first = sites.getCatalogueSources().single()

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA.copy(revision = MADARA.revision + 1)))
        runCurrent()

        assertNotSame(first, sites.getCatalogueSources().single())
    }

    // The reader, the library update and the downloads ask for the same site at once: one source, one client.
    @Test
    fun aSiteAskedForFromSeveralThreadsAtOnceHasOneSource() = runTest {
        val askers = 8
        val pool = Executors.newFixedThreadPool(askers)

        val counts = try {
            List(ROUNDS) {
                val sites = sites(backgroundScope)
                val start = CyclicBarrier(askers)

                List(askers) { pool.submit<Any?> { start.await().let { sites.sourceOfSite("chikari") } } }
                    .map { asked -> asked.get() }
                    .distinctBy(System::identityHashCode)
                    .size
            }
        } finally {
            pool.shutdown()
        }

        assertEquals(List(ROUNDS) { 1 }, counts)
    }

    // A screen reopened after the process was killed asks before the first refresh of the index.
    @Test
    fun aSourceAskedForBeforeTheIndexIsReadWaitsForIt() = runTest {
        catalog.value = ExtensionCatalog.EMPTY
        added.value = setOf("chikari")

        val factory = SourceFactory(OkHttpClient(), folder.root, backgroundScope)
        val sites = SiteSources(catalog, added, factory, backgroundScope, current = {
            catalogOf(CHIKARI, CHIKARI.copy(key = "library", name = "Library")).also { catalog.value = it }
        })

        val source = sites.getCatalogueSources().single()

        assertEquals("Chikari", source.name)
        assertEquals("Library", sites.ofSite("library")?.name)
    }
}
