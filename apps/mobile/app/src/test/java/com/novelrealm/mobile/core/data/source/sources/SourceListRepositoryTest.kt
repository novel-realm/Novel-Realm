package com.novelrealm.mobile.core.data.source.sources

import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.index.ExtensionIcon
import com.novelrealm.mobile.core.data.source.logoPath
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val SITES = listOf(TestSite("zeta", "Zeta"), TestSite("alpha", "Alpha", logo = "alpha"),
    TestSite("lumiere", "Lumière", "fr", logo = "alpha"), TestSite("tokyo", "Tokyo", "ja", adult = true))

private fun SourceEntry.logo() = (icon as? ExtensionIcon)?.path

class SourceListRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")

    private suspend fun TestScope.repository(): SourceListRepository {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val registry = extensions.registry(preferences.addedExtensions, backgroundScope)

        extensions.index.current()
        SITES.forEach { preferences.addedExtensions += it.key }
        runCurrent()

        return SourceListRepository(registry, preferences)
    }

    @Test
    fun theSourcesOfAnExtensionAreThoseOfItsSiteAndHidingAllDisablesThemInTheSourcesTab() = runTest {
        val repository = repository()
        val before = repository.sourcesOf("alpha").first()

        repository.setShown(before.map { it.source.id }, shown = false)

        val after = repository.sourcesOf("alpha").first()

        assertEquals(listOf("Alpha" to true), before.map { it.source.name to it.enabled })
        assertEquals(listOf("Alpha" to false), after.map { it.source.name to it.enabled })
        assertEquals(listOf("Lumière", "Zeta"), repository.enabledSources.first().map { it.name })
    }

    @Test
    fun theSourcesOfTheEnabledLanguagesAreListedByNameAndTheLastUsedTwice() = runTest {
        val repository = repository()
        val before = repository.enabledSources.first()

        preferences.lastUsedSource.set(idOf("Zeta", before))

        val after = repository.enabledSources.first()

        assertEquals(listOf("Alpha", "Lumière", "Zeta"), before.map { it.name })
        assertEquals(listOf("Alpha", "Lumière", "Zeta", "Zeta"), after.map { it.name })
        assertEquals(listOf(false, false, false, true), after.map { it.usedLast })
    }

    @Test
    fun aHiddenRatingTakesAnInstalledSourceOutOfEveryListAndTheSwitchBringsItBack() = runTest {
        val repository = repository()

        preferences.enabledLanguages += "ja"
        preferences.hiddenRatings += ContentRating.MIXED

        val shown = repository.enabledSources.first().map { it.name }
        val languages = repository.languagesWithSources.first().keys
        val ofTokyo = repository.sourcesOf("tokyo").first()

        preferences.applyRatingsToInstalled.set(false)

        assertEquals(listOf("Alpha", "Lumière", "Zeta"), shown)
        assertFalse("ja" in languages)
        assertEquals(emptyList<ExtensionSource>(), ofTokyo)
        assertEquals(shown + "Tokyo", repository.enabledSources.first().map { it.name }.sortedBy { it == "Tokyo" })
        assertTrue("ja" in repository.languagesWithSources.first())
    }

    @Test
    fun aPinIsMarkedAndAHiddenSourceLeavesTheList() = runTest {
        val repository = repository()
        val sources = repository.enabledSources.first()

        repository.togglePin(idOf("Alpha", sources))
        repository.toggleHidden(idOf("Zeta", sources))

        val after = repository.enabledSources.first()

        assertEquals(listOf("Alpha" to true, "Lumière" to false), after.map { it.name to it.pinned })
    }

    @Test
    fun everyLanguageListsItsSourcesTheEnabledLanguagesFirstAndTheHiddenSourcesLast() = runTest {
        val repository = repository()

        repository.toggleHidden(idOf("Alpha", repository.enabledSources.first()))
        repository.toggleLanguage("ja")
        repository.toggleLanguage("fr")

        val byLanguage = repository.languagesWithSources.first()

        assertEquals(listOf("en", "ja", "fr"), byLanguage.keys.toList())
        assertEquals(listOf("Zeta", "Alpha"), byLanguage.getValue("en").map { it.source.name })
    }

    @Test
    fun eachSourceCarriesTheLogoOfItsSiteWhichItsLanguagesShare() = runTest {
        val repository = repository()
        val logo = logoPath(SITES[1])

        val listed = repository.enabledSources.first().associate { it.name to it.logo() }
        val byLanguage = repository.languagesWithSources.first().values.flatten()
            .associate { it.source.name to it.source.logo() }

        assertEquals(mapOf("Alpha" to logo, "Lumière" to logo, "Zeta" to null), listed)
        assertEquals(listed + ("Tokyo" to null), byLanguage)
    }
}

private fun idOf(name: String, sources: List<SourceEntry>) = sources.first { it.name == name }.id
