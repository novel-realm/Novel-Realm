package com.novelrealm.mobile.core.data.syncstatus

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.synccover.CoverTransfer
import com.novelrealm.mobile.core.data.synccover.CustomCovers
import com.novelrealm.mobile.core.data.synccover.FakeCoverApi
import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SITE
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import com.novelrealm.mobile.core.data.syncschedule.RecordedSyncWork
import com.novelrealm.mobile.core.data.syncschedule.SyncHooks
import com.novelrealm.mobile.core.data.syncschedule.SyncScheduler
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TOO_LONG = "notes too long"

/** What the server refused, as the sync line, the community calls and the sign-out count it. */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncStatusRepositoryTest {

    private val server = FakeSyncServer().apply { notesLimit = TOO_LONG.length - 1 }
    private val work = RecordedSyncWork()
    private val covers = CustomCovers(CoverCache { Files.createTempDirectory("covers").toFile() })

    private fun TestScope.scheduler(phone: SyncDevice) =
        SyncScheduler(work, phone.loop, phone.fixture.handler, backgroundScope, object : SyncHooks {})

    private fun TestScope.statusOf(phone: SyncDevice, scheduler: SyncScheduler = scheduler(phone)) =
        SyncStatusRepository(phone.fixture.handler, phone.loop, scheduler,
            CoverTransfer(FakeCoverApi(), covers, phone.fixture.handler, coroutineContext))

    private suspend fun SyncDevice.note(text: String) =
        NovelRepository(fixture.handler).update(NovelUpdate(novelRow().id) { notes = text })

    private suspend fun SyncStatusRepository.counts() = status().first().let { it.pending to it.refusals.size.toLong() }

    private suspend fun TestScope.refusalsOf(phone: SyncDevice) = statusOf(phone).status().first().refusals

    private suspend fun SyncDevice.refuse(entity: String, key: String, reason: String) = fixture.handler.write {
        database.sync_rejectionQueries.upsert(entity, key, reason, retryable = false, syncVersion = 1, at = 0)
    }

    /** A phone whose novel the server refuses for its notes, with a chapter read since. */
    private suspend fun refusedPhone(): SyncDevice {
        val phone = SyncDevice.open(server)

        phone.addNovel()
        phone.note(TOO_LONG)
        phone.markRead(phone.chapterRows().first().id)
        phone.sync()

        return phone
    }

    @Test
    fun aRefusedNovelAndItsChaptersAreRefusedAndNotWaiting() = runTest {
        val phone = refusedPhone()
        val scheduler = scheduler(phone)
        val status = statusOf(phone, scheduler)

        assertEquals(0L to 1L, status.counts())
        assertFalse(scheduler.hasPending())

        phone.addNovel("Delta")

        assertEquals(1L to 1L, status.counts())
        assertTrue(scheduler.hasPending())
    }

    @Test
    fun aRefusalGoesOnceTheServerTakesTheCorrectedNovelWithItsReading() = runTest {
        val phone = refusedPhone()
        val status = statusOf(phone)

        phone.note("short")
        phone.sync()

        assertEquals(0L to 0L, status.counts())
        assertEquals(true, server.novels.values.single().chapters.values.first().read?.value)
    }

    @Test
    fun aRefusedNovelCorrectedOnAnotherDeviceGoesAgainWithItsReading() = runTest {
        val phone = refusedPhone()
        val tablet = SyncDevice.open(server)
        val status = statusOf(phone)

        tablet.addNovel()
        tablet.note("short")
        tablet.execute("UPDATE novel SET user_notes_modified_at = user_notes_modified_at + 1000")
        tablet.sync()
        phone.sync()

        assertEquals("short", phone.novelRow().notes)
        assertEquals(0L to 0L, status.counts())
        assertEquals(true, server.novels.values.single().chapters.values.first().read?.value)
    }

    @Test
    fun aSyncTheMemberAsksForSendsWhatWasRefusedAgain() = runTest {
        val phone = refusedPhone()
        val status = statusOf(phone)

        server.notesLimit = Int.MAX_VALUE
        status.syncNow()
        runCurrent()

        assertEquals(1, work.syncs)

        phone.sync()

        assertEquals(TOO_LONG, server.novels.values.single().notes?.value)
        assertEquals(true, server.novels.values.single().chapters.values.first().read?.value)
        assertEquals(0L to 0L, status.counts())
    }

    @Test
    fun aNovelRefusedAgainStaysOnThePhoneAndIsCountedOnce() = runTest {
        val phone = refusedPhone()
        val status = statusOf(phone)

        status.syncNow()
        runCurrent()

        assertEquals(2L to 1L, status.counts())

        phone.sync()

        assertEquals(0L to 1L, status.counts())
        assertEquals(TOO_LONG, phone.novelRow().notes)
    }

    @Test
    fun aSyncTheMemberAsksForForgetsTheRefusalOfAChapterThatIsGone() = runTest {
        val phone = SyncDevice.open(server)
        val status = statusOf(phone)
        phone.addNovel()
        phone.refuse("chapter", "$SITE|/novel/river|/gone", "SYNC_ADDRESS_INVALID")

        phone.sync()
        assertEquals(1, status.status().first().refusals.size)

        status.syncNow()
        runCurrent()
        phone.sync()

        assertEquals(0L to 0L, status.counts())
    }

    @Test
    fun aRefusedNovelIsNamedWithTheCodeOfItsReason() = runTest {
        val phone = refusedPhone()

        assertEquals(listOf(SyncRefusal("River", "SYNC_NOTES_TOO_LONG", phone.novelRow().id)), refusalsOf(phone))
    }

    @Test
    fun aNovelRefusedForItselfItsHistoryAndItsChaptersIsNamedOnceForItself() = runTest {
        val phone = SyncDevice.open(server)
        val river = phone.addNovel()
        val delta = phone.addNovel("Delta")

        phone.refuse("history_clear", "$SITE|/novel/river", "SYNC_QUOTA_REACHED")
        phone.refuse("novel", "$SITE|/novel/river", "SYNC_NOTES_TOO_LONG")
        phone.refuse("chapter", "$SITE|/novel/river|/c/1", "SYNC_ADDRESS_INVALID")
        phone.refuse("chapter", "$SITE|/novel/delta|/c/1", "SYNC_ADDRESS_INVALID")
        phone.refuse("chapter", "$SITE|/novel/delta|/c/2", "SYNC_ADDRESS_INVALID")
        phone.refuse("novel", "$SITE|/novel/gone", "SYNC_NOTES_TOO_LONG")

        assertEquals(setOf(SyncRefusal("River", "SYNC_NOTES_TOO_LONG", river.id),
            SyncRefusal("Delta", "SYNC_ADDRESS_INVALID", delta.id)), refusalsOf(phone).toSet())
    }

    @Test
    fun aRefusedCategoryIsNamedAndTheRefusedSettingsAreOneLine() = runTest {
        val phone = SyncDevice.open(server)
        val categories = CategoryRepository(phone.fixture.handler)

        categories.insert(NewCategory("Adventure", 0))

        val uuid = categories.getAll().single { it.name == "Adventure" }.uuid

        phone.refuse("category", uuid, "SYNC_QUOTA_REACHED")
        phone.refuse("preference", "reader.font", "SYNC_PREFERENCE_INVALID")
        phone.refuse("preference", "reader.theme", "SYNC_PREFERENCE_INVALID")

        assertEquals(setOf(SyncRefusal("Adventure", "SYNC_QUOTA_REACHED", null),
            SyncRefusal(null, "SYNC_PREFERENCE_INVALID", null)), refusalsOf(phone).toSet())
    }

    @Test
    fun aSignOutTellsTheChangesThatWaitFromThoseTheServerRefused() = runTest {
        val phone = refusedPhone()
        val status = statusOf(phone)

        assertEquals(UnsentChanges(waiting = 0, refused = 2), status.flushBeforeSignOut())
    }
}
