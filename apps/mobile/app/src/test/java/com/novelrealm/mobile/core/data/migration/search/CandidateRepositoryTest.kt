package com.novelrealm.mobile.core.data.migration.search

import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.migration.MIGRATION_SITES
import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.source.RECORDED_SLUG
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.preference.store.plusAssign
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val TITLE = "I Shall Seal the Heavens"

/** A site and a language variant of it, whose novels share their rows. */
private val VARIANTS = listOf(TestSite("alpha", "Alpha"), TestSite("alpha-bis", "Alpha bis", identity = "alpha"))

private val NOVEL = MigratedNovel(1, TITLE, "alpha", "/novels/$RECORDED_SLUG")

class CandidateRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun TestScope.testbed(added: List<String>? = null, sites: List<TestSite> = MIGRATION_SITES):
        MigrationTestbed {
        val testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope, sites)

        if (added == null) testbed.start() else testbed.start(added)
        runCurrent()

        return testbed
    }

    @Test
    fun theTargetsAreTheSourcesAddedInTheEnabledLanguagesEachPinnedOrHidden() = runTest {
        val testbed = testbed(added = listOf("alpha", "beta", "lumiere"))

        testbed.preferences.pinnedSources += testbed.sourceId("Beta").toString()
        testbed.preferences.disabledSources += testbed.sourceId("Alpha").toString()

        val targets = testbed.candidates.targetSources().associate { it.entry.name to (it.entry.pinned to it.hidden) }

        assertEquals(mapOf("Alpha" to (false to true), "Beta" to (true to false)), targets)
    }

    @Test
    fun aSourceTheContentFilterLeavesOutIsNoTargetEvenWhenItWasChosenBefore() = runTest {
        val testbed = testbed(sites = listOf(TestSite("alpha", "Alpha"), TestSite("beta", "Beta", adult = true),
            TestSite("gamma", "Gamma")))
        val all = listOf("Gamma", "Beta", "Alpha")

        testbed.preferences.migrationSources.set(all.map { testbed.sourceId(it) })

        val before = testbed.candidates.chosenSources().map { it.name }

        testbed.preferences.hiddenRatings += ContentRating.MIXED

        assertEquals(all, before)
        assertEquals(listOf("Alpha", "Gamma"), testbed.candidates.targetSources().map { it.entry.name })
        assertEquals(listOf("Gamma", "Alpha"), testbed.candidates.chosenSources().map { it.name })
    }

    @Test
    fun theTargetsWaitForTheIndexThatNothingReadYet() = runTest {
        val testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)

        testbed.preferences.addedExtensions += "beta"
        runCurrent()

        assertEquals(listOf("Beta"), testbed.candidates.targetSources().map { it.entry.name })
    }

    @Test
    fun theTitlesAddTheAlternativeTitlesOfTheSiteEvenWhenItsExtensionIsNotAdded() = runTest {
        val testbed = testbed(added = listOf("beta"))

        val titles = testbed.candidates.titlesOf(NOVEL)

        assertEquals(listOf(TITLE, "Demon Sealer", "ISSTH", "我欲封天"), titles)
        assertEquals("Alpha", testbed.candidates.siteName("alpha"))
    }

    @Test
    fun aSiteNoSourceReadsGivesTheTitleAlone() = runTest {
        val testbed = testbed()

        assertEquals(listOf("Lost"), testbed.candidates.titlesOf(MigratedNovel(1, " Lost ", "nowhere", "/novels/lost")))
        assertEquals("nowhere", testbed.candidates.siteName("nowhere"))
    }

    @Test
    fun anotherSourceFindsTheNovelWithItsDetailsAndItsChapters() = runTest {
        val testbed = testbed()

        val found = testbed.candidates.search(NOVEL, listOf(TITLE), testbed.sourceId("Beta"),
            CandidateSearch(deep = false, extraQuery = null))

        assertEquals("/novels/$RECORDED_SLUG", found?.novel?.url)
        assertEquals("Beta", found?.sourceName)
        assertEquals(listOf("Demon Sealer", "ISSTH", "我欲封天"), found?.novel?.altTitles)
        assertEquals(3L, found?.chapterCount)
        assertEquals(3.0, found?.latestNumber)
    }

    @Test
    fun theVeryEditionMigratedIsNoCandidate() = runTest {
        val testbed = testbed()
        val absolute = NOVEL.copy(address = "https://alpha.example.org/novels/$RECORDED_SLUG")

        val found = testbed.candidates.search(absolute, listOf(TITLE), testbed.sourceId("Alpha"),
            CandidateSearch(deep = true, extraQuery = null))

        assertNull(found)
    }

    @Test
    fun theSameNovelReadThroughALanguageVariantOfItsSiteIsNoCandidate() = runTest {
        val testbed = testbed(sites = VARIANTS, added = listOf("alpha-bis"))

        val found = testbed.candidates.search(NOVEL, listOf(TITLE), testbed.sourceId("Alpha bis"),
            CandidateSearch(deep = false, extraQuery = null))

        assertNull(found)
    }

    @Test
    fun anExtensionIsSearchedByItsOwnAddressesBesideTheSiteItReads() = runTest {
        val testbed = testbed(added = listOf("alpha"))
        val address = "https://alpha.example.org/novels/$RECORDED_SLUG"
        val extension = HttpSource.generateId("lnreader:alpha")
        val search = CandidateSearch(deep = false, extraQuery = null)

        testbed.phone.addLnReader()
        testbed.phone.install("lnreader:alpha")
        testbed.phone.engine.novels = listOf(SNovel(address, TITLE))

        suspend fun from(key: String, url: String) =
            testbed.candidates.search(NOVEL.copy(siteKey = key, address = url), listOf(TITLE), extension, search)

        assertEquals(address, from("alpha", NOVEL.address)?.novel?.url)
        assertEquals(address, from("lnreader:alpha", NOVEL.address)?.novel?.url)
        assertNull(from("lnreader:alpha", address))
    }

    @Test
    fun aRowPickedByHandIsReadFromItsSiteWhenOnlyALanguageVariantIsAdded() = runTest {
        val testbed = testbed(sites = VARIANTS, added = listOf("alpha-bis"))
        val picked = testbed.candidates.globalSearch.search(testbed.sourceId("Alpha bis"), TITLE).first()

        val candidate = testbed.candidates.candidate(picked)

        assertEquals(picked.id, candidate?.novel?.id)
        assertEquals(3L, candidate?.chapterCount)
    }

    @Test
    fun aMatchIsARowOfThePhoneWithItsDetailsAndItsChaptersStored() = runTest {
        val testbed = testbed()

        val found = checkNotNull(testbed.candidates.search(NOVEL, listOf(TITLE), testbed.sourceId("Beta"),
            CandidateSearch(deep = false, extraQuery = null)))
        val stored = testbed.rows.novels.getNovelById(found.novel.id)
        val again = testbed.candidates.globalSearch.search(testbed.sourceId("Beta"), TITLE)

        assertEquals(found.novel.id, stored.id)
        assertEquals(listOf("Demon Sealer", "ISSTH", "我欲封天"), stored.altTitles)
        assertEquals(found.novel.id, again.first { it.url == found.novel.url }.id)
    }
}
