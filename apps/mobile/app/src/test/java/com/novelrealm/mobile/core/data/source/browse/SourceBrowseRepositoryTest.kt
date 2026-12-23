package com.novelrealm.mobile.core.data.source.browse

import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val SITES = listOf(TestSite("alpha", "Alpha"))

class SourceBrowseRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")

    private var opened: BrowseRowsFixture? = null

    private suspend fun rows(): BrowseRowsFixture =
        opened ?: BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers")).also { opened = it }

    private suspend fun TestScope.repository(extensions: ExtensionsFixture): SourceBrowseRepository {
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        return SourceBrowseRepository(BrowsedSites(registry, extensions.index, preferences), rows().browsed,
            StandardTestDispatcher(testScheduler))
    }

    /** The id of the source of alpha, read from an index of its own: an id depends on the site only. */
    private suspend fun TestScope.alphaId(): Long {
        val extensions = ExtensionsFixture(SITES, folder.newFolder("probe"), StandardTestDispatcher(testScheduler))
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        extensions.index.current()
        runCurrent()

        return registry.sources.value.keys.single()
    }

    @Test
    fun aSourceReopenedBeforeTheIndexIsReadWaitsForIt() = runTest {
        preferences.addedExtensions += "alpha"

        val id = alphaId()
        val extensions = ExtensionsFixture(SITES, folder.newFolder("app"), StandardTestDispatcher(testScheduler))
        val repository = repository(extensions)

        val source = checkNotNull(repository.source(id))

        assertEquals("Alpha", source.name)
        assertEquals("https://alpha.example.org", repository.homeUrl(source))
    }

    @Test
    fun aSourceNoAddedExtensionGivesIsMissingAndTheOneUsedLastIsKept() = runTest {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val repository = repository(extensions)

        repository.markUsed(7L)

        assertNull(repository.source(7L))
        assertEquals(7L, preferences.lastUsedSource.get())
    }

    @Test
    fun aMissingSourceIsTheStubThePhoneStoredUnderItsName() = runTest {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val repository = repository(extensions)
        val id = rows().sources.ensureSource("lost")

        val stub = repository.storedSource(id)

        assertEquals("lost", stub?.key)
        assertEquals(false, stub?.installed)
        assertNull(repository.storedSource(HttpSource.generateId("never")))
    }

    @Test
    fun aCardFollowsItsRowAsItJoinsTheLibrary() = runTest {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val repository = repository(extensions)
        val listed = rows().browsed.networkToLocalNovel(networkNovel())
        val seen = mutableListOf<Boolean>()

        backgroundScope.launch { repository.subscribe(listed).take(2).collect { seen += it.favorite } }
        runCurrent()
        rows().novels.update(NovelUpdate(listed.id) { favoriteAt = Instant.fromEpochMilliseconds(1) })
        runCurrent()

        assertFalse(listed.favorite)
        assertEquals(listOf(false, true), seen)
        assertTrue(repository.subscribe(listed).first().favorite)
    }
}
