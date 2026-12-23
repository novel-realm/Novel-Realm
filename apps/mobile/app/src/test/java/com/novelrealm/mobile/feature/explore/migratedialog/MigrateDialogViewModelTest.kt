package com.novelrealm.mobile.feature.explore.migratedialog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.novelrealm.mobile.core.data.migration.MigrationTestbed
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.RECORDED_SLUG
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NOTES = "The keeper lies from the harbour on"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class MigrateDialogViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var testbed: MigrationTestbed
    private lateinit var current: Novel
    private lateinit var target: Novel

    /** The dialog that moves a novel of Alpha, changed by [change], to one Beta lists. */
    private suspend fun TestScope.dialog(change: NovelUpdate.() -> Unit = {}): MigrateDialogViewModel {
        testbed = MigrationTestbed(folder.root, StandardTestDispatcher(testScheduler), backgroundScope)
        testbed.start()
        runCurrent()

        current = testbed.rows.fixture.novel("River", testbed.sourceId("Alpha"))
        testbed.rows.novels.update(NovelUpdate(current.id, change))
        target = testbed.candidates.globalSearch.search(testbed.sourceId("Beta"), "river")
            .first { it.url.endsWith(RECORDED_SLUG) }

        return MigrateDialogViewModel(testbed.migrations, testbed.preferences,
            SavedStateHandle(mapOf("fromNovelId" to current.id, "toNovelId" to target.id, "fromSearch" to false)))
    }

    private suspend fun MigrateDialogViewModel.opened() = uiState.first { it.applicableFlags.isNotEmpty() }

    private suspend fun inLibrary(novel: Novel) = testbed.rows.novels.getNovelById(novel.id).favorite

    @Test
    fun aBoxShowsOnlyForDataTheNovelHas() = runTest {
        assertEquals(listOf(MigrationFlag.Chapters, MigrationFlag.Categories), dialog().opened().applicableFlags)
    }

    @Test
    fun theNotesAndTheCustomCoverHaveTheirBoxesAndAnUntickedOneIsRemembered() = runTest {
        val model = dialog {
            notes = NOTES
            customCover = "sha"
        }

        assertEquals(MigrationFlag.entries, model.opened().applicableFlags)

        model.onAction(MigrateDialogAction.ToggleFlag(MigrationFlag.Notes))

        assertEquals(MigrationFlag.entries.toSet() - MigrationFlag.Notes, model.uiState.value.selectedFlags)
        assertEquals(model.uiState.value.selectedFlags, testbed.preferences.migrationFlags.get())
    }

    @Test
    fun theNovelMovesToTheTarget() = runTest {
        val model = dialog { notes = NOTES }

        model.opened()
        model.onAction(MigrateDialogAction.Migrate(copy = false))

        val ended = model.uiState.first { it.isMigrated || it.error != null }

        assertNull(ended.error)
        assertFalse(inLibrary(current))
        assertTrue(inLibrary(target))
        assertEquals(NOTES, testbed.rows.novels.getNovelById(target.id).notes)
    }

    @Test
    fun aMoveTheSiteRefusesLeavesTheDialogWithTheReason() = runTest {
        val model = dialog()

        model.opened()
        testbed.extensions.failing = setOf("beta")
        model.onAction(MigrateDialogAction.Migrate(copy = false))

        val refused = model.uiState.first { !it.isMigrating && it.error != null }

        assertNotNull(refused.error)
        assertFalse(refused.isMigrated)
        assertTrue(inLibrary(current))
    }

    @Test
    fun aDialogClosedWhileTheNovelMovesLetsItArrive() = runTest {
        val model = dialog()

        model.opened()
        model.onAction(MigrateDialogAction.Migrate(copy = false))
        model.viewModelScope.cancel()

        testbed.candidates.globalSearch.subscribe(target).first { it.favorite }

        assertFalse(inLibrary(current))
    }
}
