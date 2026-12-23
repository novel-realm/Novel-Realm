package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.chaptermark.FinishChapter
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.chaptertext.ProgressPreferences
import com.novelrealm.mobile.core.data.chaptertext.ProgressWrites
import com.novelrealm.mobile.core.data.chaptertext.ReaderDownloads
import com.novelrealm.mobile.core.data.chaptertext.ReaderProgressRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.UpsertHistory
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.syncprofile.ProfileWrites
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.DeviceIdentity
import com.novelrealm.mobile.core.database.profile.ProfileDatabase
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OPENED = 7L

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderDownloadHooksTest {

    /** A database per profile, in memory. */
    private val profiles = ProfileDatabase(
        opener = { DatabaseFixture.open().driver },
        identity = DeviceIdentity(Files.createTempDirectory("devices").toFile()),
        io = UnconfinedTestDispatcher(),
    )

    /** Downloads whose queue takes a chapter out once [edited] says so. */
    private class SlowDownloads(private val queued: Boolean) : ReaderDownloads {
        val edited = CompletableDeferred<Unit>()
        val putBack = mutableListOf<Long>()

        override suspend fun cancelQueued(chapterId: Long): Boolean {
            edited.await()

            return queued
        }

        override suspend fun queueFirst(chapterId: Long) {
            putBack += chapterId
        }

        override suspend fun downloadAhead(novel: Novel, current: Chapter, next: Chapter) = Unit

        override suspend fun deleteAfterRead(novel: Novel, chapters: List<Chapter>, finished: Chapter) = Unit

        override suspend fun deletePending() = Unit
    }

    private suspend fun TestScope.repositoryOf(downloads: ReaderDownloads): ReaderProgressRepository {
        profiles.open(ProfileKey.Account(1))

        val handler = DatabaseHandler(profiles, UnconfinedTestDispatcher(testScheduler))
        val chapters = ChapterRepository(handler)
        val store = InMemoryPreferenceStore()

        return ReaderProgressRepository(
            ProfileWrites(profiles, backgroundScope),
            ProgressWrites(PositionRepository(handler), FinishChapter(chapters), UpdateChapter(chapters),
                UpsertHistory(HistoryRepository(handler)), ChapterListRepository(handler)),
            ProgressPreferences(BasePreferences(store), LibraryPreferences(store), DownloadPreferences(store)),
            downloads,
        )
    }

    /** The chapters put back first by a reader closed while its chapter was still leaving the queue. */
    private suspend fun TestScope.putBackAfterAnEarlyClose(queued: Boolean): List<Long> {
        val downloads = SlowDownloads(queued)
        val screen = CoroutineScope(backgroundScope.coroutineContext + Job())
        val hooks = ReaderDownloadHooks(repositoryOf(downloads), screen)

        hooks.onChapterOpened(OPENED)
        runCurrent()
        screen.cancel()
        hooks.onClosed()
        downloads.edited.complete(Unit)
        runCurrent()

        return downloads.putBack
    }

    @Test
    fun aReaderClosedWhileItsChapterLeavesTheQueuePutsItBackFirst() = runTest {
        assertEquals(listOf(OPENED), putBackAfterAnEarlyClose(queued = true))
    }

    @Test
    fun aChapterThatWasNotQueuedIsNotQueuedAsItsReaderCloses() = runTest {
        assertEquals(emptyList<Long>(), putBackAfterAnEarlyClose(queued = false))
    }

    @Test
    fun aReaderThatClosesOnceAnotherAccountIsOpenQueuesNothingThere() = runTest {
        val downloads = SlowDownloads(queued = true)
        val hooks = ReaderDownloadHooks(repositoryOf(downloads), backgroundScope)

        downloads.edited.complete(Unit)
        hooks.onChapterOpened(OPENED)
        runCurrent()
        profiles.open(ProfileKey.Account(2))
        hooks.onClosed()
        runCurrent()

        assertEquals(emptyList<Long>(), downloads.putBack)
    }
}
