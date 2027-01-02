package com.novelrealm.mobile.feature.explore.migrationlist

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.migration.search.MigrationPick
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Alpha in two languages, of which the member added only the second, and Beta, the site of the novel migrated. */
private val SITES = listOf(TestSite("alpha", "Alpha"), TestSite("alpha-bis", "Alpha bis", identity = "alpha"),
    TestSite("beta", "Beta"))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class MigrationListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var testbed: MigrationTestbed
    private lateinit var migrated: Novel

    /** The list of one novel of Beta, whose title no site finds, with no source to search. */
    private suspend fun TestScope.list(): MigrationListViewModel {
        testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope, SITES)
        testbed.start(added = listOf("alpha-bis", "beta"))
        runCurrent()

        migrated = testbed.rows.fixture.novel("River", testbed.sourceId("Beta"))

        return MigrationListViewModel(testbed.candidates, testbed.migrations, testbed.preferences, testbed.picks,
            SavedStateHandle(mapOf("novelIds" to "${migrated.id}", "extraQuery" to "")))
    }

    private suspend fun MigrationListViewModel.result(wanted: (MigratingNovel) -> Boolean) =
        uiState.first { state -> state.items.any(wanted) }.items.single()

    @Test
    fun aNovelPickedInsideOneSourceBecomesTheMatchOfTheSameMigration() = runTest {
        val model = list()

        model.result { it.result == MatchResult.NotFound }

        val target = testbed.candidates.globalSearch.search(testbed.sourceId("Alpha bis"), "heavens").first()

        model.onAction(MigrationListAction.PickFromSource(migrated.id, target.id))

        val item = model.result { it.result is MatchResult.Found || it.error != null }

        assertNull(item.error)
        assertEquals(migrated.id, item.id)
        assertEquals(target.id, (item.result as? MatchResult.Found)?.candidate?.novel?.id)
    }

    @Test
    fun aNovelPickedByHandFromALanguageVariantBecomesTheMatch() = runTest {
        val model = list()

        model.result { it.result == MatchResult.NotFound }

        val picked = testbed.candidates.globalSearch.search(testbed.sourceId("Alpha bis"), "heavens").first()

        testbed.picks.leave(MigrationPick(migrated.id, picked))

        val item = model.result { it.result is MatchResult.Found || it.error != null }

        assertNull(item.error)
        assertEquals(picked.id, (item.result as? MatchResult.Found)?.candidate?.novel?.id)
        assertEquals(3L, (item.result as? MatchResult.Found)?.candidate?.chapterCount)
    }
}
