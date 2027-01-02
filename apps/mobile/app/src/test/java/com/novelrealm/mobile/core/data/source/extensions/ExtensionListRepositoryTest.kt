package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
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

        return extensions.list(preferences, backgroundScope)
    }

    @Test
    fun anExtensionDroppedByItsRepositoryComesBeforeTheOtherAddedOnes() = runTest {
        val (repository, phone) = repositoryWithList("moon Moon en 1.0.0")

        repository.add("alpha")
        phone.install("lnreader:moon")
        phone.store.remove("lnreader")

        assertEquals(listOf("Moon", "Alpha"), repository.extensions.first().added.map { it.name })
    }

    @Test
    fun theSitesOfTheEnabledLanguagesAreOfferedByNameWithThoseThisBuildCannotRead() = runTest {
        val extensions = repository().extensions.first()

        assertEquals(emptyList<ExtensionItem>(), extensions.added)
        assertEquals(listOf("Alpha", "Future", "Lumière", "Zeta"), extensions.available.map { it.name })
        assertEquals(listOf(ContentRating.MIXED, ContentRating.SAFE), extensions.available.map { it.rating }.distinct())
        assertEquals(UnavailableExtension.Reason.NEEDS_NEWER_APP, extensions.available[1].unavailable)
    }

    @Test
    fun anAddedSiteMovesToTheTopWhateverItsLanguage() = runTest {
        val repository = repository()

        repository.add("tokyo")
        repository.add("zeta")

        val extensions = repository.extensions.first()

        assertEquals(listOf("Tokyo", "Zeta"), extensions.added.map { it.name })
        assertEquals(listOf("Alpha", "Future", "Lumière"), extensions.available.map { it.name })
    }

    @Test
    fun anAddedSiteThatLeftTheIndexStaysAddedAsOrphanedUnderItsLastName() = runTest {
        val repository = repository()

        repository.add("zeta")
        repository.add("gone")
        repository.add("unseen")
        preferences.rememberExtension("gone", "Gone Site", "en")

        val added = repository.extensions.first().added

        assertEquals(listOf("Gone Site", "unseen", "Zeta"), added.map { it.name })
        assertEquals(listOf(true, true, false), added.map { it.obsolete })
        assertEquals(listOf("en", "", "en"), added.map { it.language })
    }

    @Test
    fun anOrphanedSiteLeavesTheListOnceRemoved() = runTest {
        val repository = repository()

        repository.add("gone")
        repository.remove("gone")

        val extensions = repository.extensions.first()

        assertEquals(emptyList<ExtensionItem>(), extensions.added)
        assertFalse(extensions.available.any { it.key == "gone" })
    }

    @Test
    fun theLanguagesOfTheIndexListTheEnabledOnesFirst() = runTest {
        val repository = repository()
        val before = repository.languages.first()

        preferences.enabledLanguages.set(setOf("fr"))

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
        val repository = extensions.list(preferences, backgroundScope)

        extensions.index.current()

        val added = repository.extensions.first().added

        assertEquals(listOf("gone", "Zeta"), added.map { it.name })
        assertEquals(listOf(true, false), added.map { it.obsolete })
    }

    @Test
    fun hiddenRatingsOnlyFilterAvailableExtensions() = runTest {
        val repository = repository()

        repository.add("alpha")
        preferences.hiddenRatings.set(setOf(ContentRating.MIXED))

        assertEquals(listOf("Alpha"), repository.extensions.first().added.map { it.name })

        repository.remove("alpha")

        assertEquals(listOf("Future", "Lumière", "Zeta"), repository.extensions.first().available.map { it.name })
    }

    @Test
    fun anAddedExtensionOfAHiddenRatingIsMarkedFilteredUnlessTheInstalledOnesAreSpared() = runTest {
        val repository = repository()

        repository.add("alpha")
        repository.add("zeta")
        preferences.hiddenRatings.set(setOf(ContentRating.MIXED))

        val filtered = repository.extensions.first().added

        preferences.applyRatingsToInstalled.set(false)

        val spared = repository.extensions.first().added

        assertEquals(listOf("Alpha" to false, "Zeta" to true), filtered.map { it.name to it.runs })
        assertEquals(listOf("Alpha" to true, "Zeta" to true), spared.map { it.name to it.runs })
        assertEquals(listOf(true, false), (filtered + spared).filter { it.name == "Alpha" }.map { it.filtered })
    }

    @Test
    fun anExtensionNobodyAddedStaysHiddenByItsRatingEvenWhenTheInstalledOnesAreSpared() = runTest {
        val repository = repository()

        preferences.hiddenRatings.set(setOf(ContentRating.MIXED))
        preferences.applyRatingsToInstalled.set(false)

        assertFalse(repository.extensions.first().available.any { it.name == "Alpha" })
    }

    @Test
    fun theExtensionsOfARepositoryStandBesideTheSites() = runTest {
        val (repository, phone) = repositoryWithList("delta Delta en 1.0.0\nnihon Nihon ja 1.0.0\nmoon Moon fr 1.0.0")

        repository.add("zeta")
        phone.install("lnreader:nihon")

        val extensions = repository.extensions.first()

        assertEquals(listOf("Nihon", "Zeta"), extensions.added.map { it.name })
        assertEquals(listOf("Alpha", "Delta", "Future", "Lumière", "Moon"), extensions.available.map { it.name })
        assertEquals(listOf("LNReader", null), extensions.added.map { it.repository?.title })
        assertEquals(setOf("zeta", "lnreader:nihon"), repository.addedExtensions.first())
    }

    @Test
    fun aNewerVersionLeadsTheListUntilItIsInstalled() = runTest {
        val (repository, phone) = repositoryWithList("delta Delta en 1.0.0")

        phone.install("lnreader:delta")
        listed.list = "delta Delta en 1.1.0"
        phone.store.refresh()

        val waiting = repository.extensions.first()

        phone.install("lnreader:delta")

        assertEquals(listOf("Delta" to "1.0.0"), waiting.updates.map { it.name to it.version })
        assertEquals(emptyList<ExtensionItem>(), waiting.added)
        assertEquals(listOf("Delta" to "1.1.0"), repository.extensions.first().added.map { it.name to it.version })
    }

    @Test
    fun anExtensionWhoseRepositoryIsRemovedIsOrphanedAndStillRuns() = runTest {
        val (repository, phone) = repositoryWithList("delta Delta en 1.0.0\nmoon Moon fr 1.0.0")

        phone.install("lnreader:delta")
        phone.store.remove("lnreader")

        val extensions = repository.extensions.first()

        val delta = extensions.added.single()

        assertEquals(Triple("Delta", true, true), Triple(delta.name, delta.obsolete, delta.runs))
        assertFalse(extensions.available.any { it.name == "Moon" })
    }

    @Test
    fun theLanguagesOfTheRepositoriesJoinThoseOfTheIndex() = runTest {
        val (repository, _) = repositoryWithList("seoul Seoul ko 1.0.0")

        assertEquals(listOf("en", "fr", "ja", "ko"), repository.languages.first().sorted())
    }

    private val listed = ListedExtensions("")

    private suspend fun TestScope.repositoryWithList(first: String): Pair<ExtensionListRepository, PhoneOfExtensions> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val extensions = ExtensionsFixture(SITES, folder.root, dispatcher)
        val phone = listed.phone(folder.root, backgroundScope, dispatcher)

        listed.list = first
        extensions.index.current()
        phone.addLnReader()

        return extensions.list(preferences, phone) to phone
    }
}
