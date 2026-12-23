package com.novelrealm.mobile.feature.settings.downloads

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.work.DownloadQueueRepository
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadSettingsViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val basePreferences = BasePreferences(InMemoryPreferenceStore())

    private class Screen(val bed: DownloadTestbed, val viewModel: DownloadSettingsViewModel) {
        val state get() = viewModel.uiState.value
    }

    private suspend fun TestScope.screen(prepare: suspend (DownloadTestbed) -> Unit = {}): Screen {
        val bed = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))

        prepare(bed)

        val queue = DownloadQueueRepository(bed.manager, { null }, bed.preferences)
        val viewModel = DownloadSettingsViewModel(bed.preferences, basePreferences,
            CategoryRepository(bed.db.handler), queue)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        return Screen(bed, viewModel)
    }

    @Test
    fun theSwitchesShowAndWriteTheirSettings() = runTest {
        val screen = screen()

        runCurrent()

        assertTrue(screen.state.isOn(DownloadSwitch.WIFI_ONLY))

        screen.viewModel.onAction(DownloadSettingsAction.Toggle(DownloadSwitch.WIFI_ONLY, on = false))
        screen.viewModel.onAction(DownloadSettingsAction.Toggle(DownloadSwitch.DOWNLOADED_ONLY, on = true))
        runCurrent()

        assertFalse(screen.state.isOn(DownloadSwitch.WIFI_ONLY))
        assertFalse(screen.bed.preferences.downloadOnlyOverWifi.get())
        assertTrue(basePreferences.downloadedOnly.get())
    }

    @Test
    fun theNumbersStartAtMihonsDefaultsAndKeepTheChoice() = runTest {
        val screen = screen()

        runCurrent()

        assertEquals(-1, screen.state.valueOf(DownloadNumber.REMOVE_AFTER_READ_SLOTS))
        assertEquals(0, screen.state.valueOf(DownloadNumber.DOWNLOAD_AHEAD))

        screen.viewModel.onAction(DownloadSettingsAction.Choose(DownloadNumber.DOWNLOAD_AHEAD, 5))
        runCurrent()

        assertEquals(5, screen.bed.preferences.autoDownloadWhileReading.get())
        assertEquals(5, screen.state.valueOf(DownloadNumber.DOWNLOAD_AHEAD))
    }

    @Test
    fun theShelvesAreNamedAndPickedByTheirKey() = runTest {
        val screen = screen()

        CategoryRepository(screen.bed.db.handler).insert(NewCategory("Summer", 0))
        runCurrent()

        val summer = screen.state.shelfOptions.single { it.name == "Summer" }

        screen.viewModel.onAction(
            DownloadSettingsAction.PickShelves(DownloadShelves.REMOVE_EXCLUDED, setOf(summer.key)),
        )

        runCurrent()

        assertEquals(setOf(summer.key), screen.state.keysOf(DownloadShelves.REMOVE_EXCLUDED))
        assertEquals(setOf(summer.key), screen.bed.preferences.removeExcludeCategories.get())
    }

    @Test
    fun theQueueRowTellsHowManyChaptersWaitAndThatTheyArePaused() = runTest {
        val screen = screen()
        val (novel, chapters) = screen.bed.novelWithChapters(4)

        screen.bed.manager.downloadChapters(novel, chapters, autoStart = false)
        runCurrent()

        assertEquals(QueueSummary(4, paused = true), screen.state.queue)
    }

    @Test
    fun theQueueRowCountsTheChaptersInErrorAsTheQueueDoes() = runTest {
        val screen = screen { bed ->
            val (novel, chapters) = bed.novelWithChapters(3)

            bed.manager.downloadChapters(novel, chapters, autoStart = false)
            bed.manager.queueState.value.first().status = Download.State.ERROR
        }

        runCurrent()

        assertEquals(QueueSummary(3, paused = true), screen.state.queue)
    }
}
