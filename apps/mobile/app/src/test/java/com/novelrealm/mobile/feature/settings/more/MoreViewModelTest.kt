package com.novelrealm.mobile.feature.settings.more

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
class MoreViewModelTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val basePreferences = BasePreferences(InMemoryPreferenceStore())

    private class Screen(val bed: DownloadTestbed, val viewModel: MoreViewModel) {
        val state get() = viewModel.uiState.value
    }

    private suspend fun TestScope.screen(prepare: suspend (DownloadTestbed) -> Unit = {}): Screen {
        val bed = DownloadTestbed.open(backgroundScope, UnconfinedTestDispatcher(testScheduler))

        prepare(bed)

        val queue = DownloadQueueRepository(bed.manager, { null }, bed.preferences)
        val viewModel = MoreViewModel(basePreferences, queue)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        return Screen(bed, viewModel)
    }

    @Test
    fun theModesReadExistingPreferencesAndWriteChangesWithoutAQueue() = runTest {
        basePreferences.downloadedOnly.set(true)

        val screen = screen()

        runCurrent()

        assertTrue(screen.state.downloadedOnly)
        assertFalse(screen.state.privateReading)
        assertEquals(QueueSummary(), screen.state.queue)

        screen.viewModel.onAction(MoreAction.DownloadedOnly(false))
        screen.viewModel.onAction(MoreAction.PrivateReading(true))
        runCurrent()

        assertFalse(basePreferences.downloadedOnly.get())
        assertTrue(basePreferences.incognitoMode.get())
        assertTrue(screen.state.privateReading)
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
