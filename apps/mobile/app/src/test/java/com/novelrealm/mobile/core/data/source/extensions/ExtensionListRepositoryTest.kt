package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.index.AppEngine
import com.novelrealm.mobile.core.data.source.index.ExtensionIcon
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.logoPath
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val SITES = listOf(
    TestSite("zeta", "Zeta", logo = "zeta"),
    TestSite("alpha", "Alpha", adult = true),
    TestSite("lumiere", "Lumière", "fr"),
    TestSite("tokyo", "Tokyo", "ja"),
    TestSite("future", "Future", minAppEngine = AppEngine.VERSION + 1, logo = "zeta"),
)

class ExtensionListRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")

    private suspend fun TestScope.repository(): ExtensionListRepository {
        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))

        extensions.index.current()

        return ExtensionListRepository(extensions.index, preferences)
    }

    @Test
    fun theSitesOfTheEnabledLanguagesAreOfferedByNameWithThoseThisBuildCannotRead() = runTest {
        val extensions = repository().extensions.first()

        assertEquals(emptyList<ExtensionItem>(), extensions.added)
        assertEquals(listOf("Alpha", "Future", "Lumière", "Zeta"), extensions.available.map { it.name })
        assertEquals(listOf(true, false, false, false), extensions.available.map { it.adult })
        assertEquals(UnavailableExtension.Reason.NEEDS_NEWER_APP, extensions.available[1].unavailable)
    }

    @Test
    fun anAddedSiteMovesToTheTopWhateverItsLanguage() = runTest {
        val repository = repository()

        repository.setAdded("tokyo", added = true)
        repository.setAdded("zeta", added = true)

        val extensions = repository.extensions.first()

        assertEquals(listOf("Tokyo", "Zeta"), extensions.added.map { it.name })
        assertEquals(listOf("Alpha", "Future", "Lumière"), extensions.available.map { it.name })
    }

    @Test
    fun anAddedSiteThatLeftTheIndexStaysAddedAsOrphanedUnderItsLastName() = runTest {
        val repository = repository()

        repository.setAdded("zeta", added = true)
        repository.setAdded("gone", added = true)
        repository.setAdded("unseen", added = true)
        preferences.rememberExtension("gone", "Gone Site", "en")

        val added = repository.extensions.first().added

        assertEquals(listOf("Gone Site", "unseen", "Zeta"), added.map { it.name })
        assertEquals(listOf(true, true, false), added.map { it.obsolete })
        assertEquals(listOf("en", "", "en"), added.map { it.language })
    }

    @Test
    fun anOrphanedSiteLeavesTheListOnceRemoved() = runTest {
        val repository = repository()

        repository.setAdded("gone", added = true)
        repository.setAdded("gone", added = false)

        val extensions = repository.extensions.first()

        assertEquals(emptyList<ExtensionItem>(), extensions.added)
        assertFalse(extensions.available.any { it.key == "gone" })
    }

    @Test
    fun theLanguagesOfTheIndexListTheEnabledOnesFirst() = runTest {
        val repository = repository()
        val before = repository.languages.first()

        repository.toggleLanguage("en")

        assertEquals(listOf("en", "fr", "ja"), before)
        assertEquals(listOf("fr", "en", "ja"), repository.languages.first())
    }

    @Test
    fun eachSiteCarriesItsLogoEvenOneThisBuildCannotRead() = runTest {
        val extensions = repository().extensions.first()

        val logos = extensions.available.associate { it.name to (it.icon as? ExtensionIcon)?.path }

        assertEquals(mapOf("Alpha" to null, "Future" to logoPath(SITES[0]), "Lumière" to null,
            "Zeta" to logoPath(SITES[0])), logos)
    }

    @Test
    fun aRefreshWithoutNetworkSaysSo() = runTest {
        assertFalse(repository().refresh())
    }

    @Test
    fun aSiteTheMemberHadAddedThatLeftTheIndexStaysObsoleteUnderItsKey() = runTest {
        val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "fr")

        preferences.addedExtensions.set(setOf("zeta", "gone"))

        val extensions = ExtensionsFixture(SITES, folder.root, StandardTestDispatcher(testScheduler))
        val repository = ExtensionListRepository(extensions.index, preferences)

        extensions.index.current()

        val added = repository.extensions.first().added

        assertEquals(listOf("gone", "Zeta"), added.map { it.name })
        assertEquals(listOf(true, false), added.map { it.obsolete })
    }

    @Test
    fun hiddenRatingsOnlyFilterAvailableExtensions() = runTest {
        val repository = repository()

        repository.setAdded("alpha", added = true)
        preferences.hiddenRatings.set(setOf(ContentRating.MIXED))

        assertEquals(listOf("Alpha"), repository.extensions.first().added.map { it.name })

        repository.setAdded("alpha", added = false)

        assertEquals(listOf("Future", "Lumière", "Zeta"), repository.extensions.first().available.map { it.name })
    }
}
