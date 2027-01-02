package com.novelrealm.mobile.core.data.source.globalsearch

import com.novelrealm.mobile.core.data.source.CachingSite
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.RECORDED_SLUG
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SERIES = "/api/series"

private val SITES = listOf(TestSite("zeta", "Zeta"), TestSite("alpha", "Alpha"), TestSite("lumiere", "Lumière", "fr"),
    TestSite("tokyo", "Tokyo", "ja"))

class GlobalSearchRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")
    private lateinit var extensions: ExtensionsFixture
    private var opened: BrowseRowsFixture? = null

    private suspend fun rows(): BrowseRowsFixture =
        opened ?: BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers")).also { opened = it }

    private suspend fun TestScope.repository(registry: SourceRegistry) =
        GlobalSearchRepository(registry, preferences, rows().browsed, StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.registry(sites: List<TestSite> = SITES, cached: CachingSite? = null): SourceRegistry {
        extensions = ExtensionsFixture(sites, folder.root, StandardTestDispatcher(testScheduler))

        val network = cached?.client ?: extensions.site.client
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope, network)

        extensions.index.current()
        sites.forEach { preferences.addedExtensions += it.key }
        runCurrent()

        return registry
    }

    @Test
    fun theSourcesOfTheEnabledLanguagesAreSearchedThePinnedOnesFirst() = runTest {
        val repository = repository(registry())
        val zeta = repository.sources(pinnedOnly = false).first { it.name == "Zeta" }

        preferences.pinnedSources += zeta.id.toString()

        assertEquals(listOf("Zeta", "Alpha", "Lumière"), repository.sources(pinnedOnly = false).map { it.name })
        assertEquals(listOf("Zeta"), repository.sources(pinnedOnly = true).map { it.name })
    }

    @Test
    fun aSearchReadsTheFirstPageOfTheSourceWithItsDefaultFilters() = runTest {
        val repository = repository(registry())
        val alpha = repository.sources(pinnedOnly = false).first { it.name == "Alpha" }

        val novels = repository.search(alpha.id, "heavens")
        val request = extensions.site.requests.single { it.url.encodedPath == "/api/series" }.url

        assertEquals(listOf("/novels/$RECORDED_SLUG", "/novels/a-quiet-river"), novels.map { it.url })
        assertEquals("alpha.example.org", request.host)
        assertEquals("heavens", request.queryParameter("q"))
        assertEquals("0", request.queryParameter("offset"))
    }

    @Test
    fun aSearchThatFailedOrFoundNothingLeavesTheCacheSoTheNextSearchAsksTheSiteAgain() = runTest {
        val site = CachingSite(folder.newFolder("cache"))
        val answers = mutableListOf("markup the source no longer reads", """{"items":[],"total":0}""",
            recorded("chikari/series.json"))

        site.answer = { path -> if (path == SERIES) answers.first() else recorded("chikari/genres.json") }

        val registry = registry(listOf(TestSite("cached", "Cached", baseUrl = site.baseUrl)), site)
        val repository = repository(registry)
        val cached = repository.sources(pinnedOnly = false).single()

        val results = site.use {
            List(answers.size) { runCatching { repository.search(cached.id, "heavens") }.also { answers.removeAt(0) } }
        }

        assertTrue(results[0].isFailure)
        assertEquals(emptyList<String>(), results[1].getOrThrow().map { it.url })
        assertEquals(listOf("/novels/$RECORDED_SLUG", "/novels/a-quiet-river"), results[2].getOrThrow().map { it.url })
        assertEquals(3, site.hits(SERIES))
    }

    @Test
    fun aResultIsTheRowOfThePhoneThatTheSameNovelFoundAgainFinds() = runTest {
        val repository = repository(registry())
        val alpha = repository.sources(pinnedOnly = false).first { it.name == "Alpha" }

        val first = repository.search(alpha.id, "heavens")
        val again = repository.search(alpha.id, "heavens")

        assertTrue(first.all { it.id > 0 && it.source == alpha.id })
        assertEquals(first.map { it.id }, again.map { it.id })
        assertEquals(first.map { it.title }, first.map { rows().novels.getNovelById(it.id).title })
    }

    @Test
    fun globalSearchSkipsHiddenRatingsEvenForPinnedSources() = runTest {
        val sites = listOf(TestSite("mixed", "Mixed", adult = true), TestSite("safe", "Safe"))
        val repository = repository(registry(sites))
        val mixed = repository.sources(pinnedOnly = false).first { it.name == "Mixed" }

        preferences.pinnedSources += mixed.id.toString()
        preferences.hiddenRatings += ContentRating.MIXED

        assertEquals(listOf("Safe"), repository.sources(pinnedOnly = false).map { it.name })
        assertTrue(repository.sources(pinnedOnly = true).isEmpty())
    }

    @Test
    fun globalSearchKeepsAnInstalledSourceOfAHiddenRatingWhenTheInstalledOnesAreSpared() = runTest {
        val repository = repository(registry(listOf(TestSite("mixed", "Mixed", adult = true))))

        preferences.hiddenRatings += ContentRating.MIXED

        val filtered = repository.sources(pinnedOnly = false).map { it.name } to repository.hasSources()

        preferences.applyRatingsToInstalled.set(false)

        assertEquals(emptyList<String>() to false, filtered)
        assertEquals(listOf("Mixed") to true, repository.sources(pinnedOnly = false).map { it.name } to
            repository.hasSources())
    }
}
