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
import org.junit.Assert.assertNull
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

class SourceRegistryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val catalog = MutableStateFlow(catalogOf(CHIKARI, MADARA_SITE))
    private val added = MutableStateFlow(emptySet<String>())

    private fun registry(scope: CoroutineScope) =
        SourceRegistry(catalog, added, SourceFactory(OkHttpClient(), folder.root, scope), scope)

    @Test
    fun onlyTheExtensionsTheMemberAddedHaveASource() = runTest {
        val registry = registry(backgroundScope)

        runCurrent()

        val before = registry.getCatalogueSources()

        added.value = setOf("chikari")
        runCurrent()

        val source = registry.getCatalogueSources().single()

        assertEquals(emptyList<Any>(), before)
        assertTrue(source is ChikariSource)
        assertSame(source, registry.get(source.id))
        assertEquals(listOf(source), registry.getOnlineSources())
    }

    @Test
    fun eachSiteTheMemberAddedIsToldToTheStubsSoItsNameOutlivesItsFile() = runTest {
        val told = mutableListOf<String>()

        SourceRegistry(catalog, added, SourceFactory(OkHttpClient(), folder.root, backgroundScope), backgroundScope) {
            told += it.name
        }

        added.value = setOf("chikari")
        runCurrent()

        assertEquals(listOf("Chikari"), told.distinct())
    }

    @Test
    fun aSourceOutlivesARefreshThatLeftItsFileAsItWas() = runTest {
        val registry = registry(backgroundScope)

        added.value = setOf("chikari")
        runCurrent()

        val first = registry.getCatalogueSources().single()

        catalog.value = catalogOf(CHIKARI).copy(revision = 2)
        runCurrent()

        val kept = registry.getCatalogueSources().single()

        catalog.value = catalogOf(CHIKARI.copy(revision = 2))
        runCurrent()

        assertSame(first, kept)
        assertNotSame(first, registry.getCatalogueSources().single())
    }

    @Test
    fun aSiteWhoseThemeFileIsMissingHasNoSource() = runTest {
        val registry = registry(backgroundScope)

        added.value = setOf("themed")
        runCurrent()

        assertEquals(emptyMap<Long, Any>(), registry.sources.value)
    }

    @Test
    fun aSiteOfAThemeIsBuiltByTheEngineOfItsTheme() = runTest {
        val registry = registry(backgroundScope)

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA))
        added.value = setOf("themed")
        runCurrent()

        assertTrue(registry.getCatalogueSources().single() is Madara)
    }

    @Test
    fun aChangedThemeRebuildsTheSourcesOfItsSites() = runTest {
        val registry = registry(backgroundScope)

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA))
        added.value = setOf("themed")
        runCurrent()

        val first = registry.getCatalogueSources().single()

        catalog.value = catalogOf(MADARA_SITE, themes = listOf(MADARA.copy(revision = MADARA.revision + 1)))
        runCurrent()

        assertNotSame(first, registry.getCatalogueSources().single())
    }

    // The reader, the library update and the downloads ask for the same site at once: one source, one client.
    @Test
    fun aSiteAskedForFromSeveralThreadsAtOnceHasOneSource() = runTest {
        val askers = 8
        val pool = Executors.newFixedThreadPool(askers)

        val counts = try {
            List(ROUNDS) {
                val registry = registry(backgroundScope)
                val start = CyclicBarrier(askers)

                List(askers) { pool.submit<Any?> { start.await().let { registry.sourceOfSite("chikari") } } }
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
        val registry = SourceRegistry(catalog, added, factory, backgroundScope, current = {
            catalogOf(CHIKARI, CHIKARI.copy(key = "library", name = "Library")).also { catalog.value = it }
        })

        val source = registry.getCatalogueSources().single()

        assertEquals("Chikari", source.name)
        assertSame(source, registry.ofNovel(source.id, siteKey = "library"))
        assertEquals("Library", registry.ofNovel(sourceId = 7, siteKey = "library")?.name)
        assertNull(registry.ofNovel(sourceId = 7, siteKey = null))
    }
}
