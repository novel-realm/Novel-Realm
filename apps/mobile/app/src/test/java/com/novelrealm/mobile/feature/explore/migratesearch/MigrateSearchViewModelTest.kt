package com.novelrealm.mobile.feature.explore.migratesearch

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.migration.search.MigrationPick
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchAction
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class MigrateSearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var testbed: MigrationTestbed
    private lateinit var migrated: Novel

    /** The search of a novel of Alpha on [sources], in that order, the sites of [failing] answering an error. */
    private suspend fun TestScope.search(sources: List<String>, failing: Set<String> = emptySet(),
        fromList: Boolean = false): MigrateSearchViewModel {
        testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)
        testbed.start()
        runCurrent()

        testbed.extensions.failing = failing
        testbed.preferences.migrationSources.set(sources.map { testbed.sourceId(it) })
        migrated = testbed.rows.fixture.novel("River", testbed.sourceId("Alpha"))

        return MigrateSearchViewModel(testbed.candidates, testbed.migrations, testbed.picks,
            SavedStateHandle(mapOf("novelId" to migrated.id, "fromList" to fromList)))
    }

    /** The searches once every source answered, on the threads of OkHttp. */
    private suspend fun MigrateSearchViewModel.answered() =
        uiState.first { it.search.total > 0 && it.search.progress == it.search.total }.search.items

    /** The row of the first novel the first source found. */
    private fun MigrateSearchViewModel.firstRow(): StateFlow<Novel> =
        (uiState.value.search.items.first().result as SearchItemResult.Success).novels.first()

    private fun askedHosts() = testbed.extensions.site.requests.filter { it.url.encodedPath == "/api/series" }
        .map { it.url.host.substringBefore('.') }

    @Test
    fun theSourcesWithResultsComeFirstInTheOrderTheMemberGave() = runTest {
        val model = search(listOf("Gamma", "Beta", "Alpha"), failing = setOf("gamma"))

        assertEquals(listOf("Beta", "Alpha", "Gamma"), model.answered().map { it.source.name })
    }

    @Test
    fun aResultShowsTheLibraryOnceTheMemberAddedItsNovel() = runTest {
        val model = search(listOf("Beta"))

        model.answered()

        val row = model.firstRow()
        val listed = row.value

        testbed.rows.novels.update(NovelUpdate(listed.id) { favoriteAt = Instant.fromEpochMilliseconds(1) })

        assertFalse(listed.favorite)
        assertEquals(listed.id, row.first { it.favorite }.id)
    }

    @Test
    fun theSameWordsAskAgainOnlyTheSiteThatFailed() = runTest {
        val model = search(listOf("Beta", "Gamma"), failing = setOf("gamma"))

        model.answered()

        val asked = askedHosts().size

        testbed.extensions.failing = emptySet()
        model.onAction(MigrateSearchAction.Search(GlobalSearchAction.Search))
        model.uiState.first { state -> state.search.items.all { it.result is SearchItemResult.Success } }

        assertEquals(listOf("gamma"), askedHosts().drop(asked))
    }

    @Test
    fun aSearchAsksOnlyTheSourcesTheMemberChose() = runTest {
        val model = search(listOf("Gamma"))
        val asked = model.answered().map { it.source.name }

        testbed.preferences.migrationSources.set(emptyList())
        model.onAction(MigrateSearchAction.Search(GlobalSearchAction.ChangeQuery("Sealer")))
        model.onAction(MigrateSearchAction.Search(GlobalSearchAction.Search))

        val none = model.uiState.first { it.search.searchedQuery == "Sealer" }

        assertEquals(listOf("Gamma"), asked)
        assertEquals(0, none.search.total)
        assertEquals(listOf("gamma"), askedHosts())
    }

    @Test
    fun aNovelPickedForTheListIsLeftForItAndClosesTheSearch() = runTest {
        val model = search(listOf("Beta"), fromList = true)

        model.answered()

        val novel = model.firstRow().value

        model.onAction(MigrateSearchAction.Pick(novel))

        assertEquals(MigrationPick(migrated.id, novel), testbed.picks.pick.value)
        assertTrue(model.uiState.value.picked)
    }
}
