package com.novelrealm.mobile.core.data.syncschedule

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sync.SyncedPreferenceRepository
import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SITE
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import com.novelrealm.mobile.core.data.syncrun.SyncOutcome
import com.novelrealm.mobile.core.data.syncrun.TOLERANCE_MILLIS
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOUR_MILLIS = 3_600_000L

/** A stamp ahead of the server's clock but within what it accepts. */
private const val LATER_MILLIS = 90_000L

/**
 * The sync of plan 2.10 against [FakeSyncServer], the model of the server that follows the shared vectors: what a
 * batch collects, the batch sent again after a lost answer, the echo and its conflicts, the merges, the refusals, the
 * reset of the server.
 */
class SyncWorkerTest {

    private suspend fun readAndPosition(device: SyncDevice) {
        val chapters = device.chapterRows()

        device.markRead(chapters[0].id)
        PositionRepository(device.fixture.handler).setPosition(chapters[1].id, ChapterPosition(4, 20))
        HistoryRepository(device.fixture.handler).upsertHistory(
            HistoryUpdate(chapters[0].id, Instant.fromEpochMilliseconds(device.server.now()), 60_000),
        )
    }

    @Test
    fun aBatchCarriesEveryChangeMarkedAndClearsTheirMarks() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val novel = phone.addNovel()
        val categories = CategoryRepository(phone.fixture.handler)

        readAndPosition(phone)
        categories.insert(NewCategory("Fantasy", 0))

        val fantasy = categories.getAll().last().id

        NovelCategoryRepository(phone.fixture.handler).setNovelCategories(novel.id, listOf(fantasy))
        SyncedPreferenceRepository(phone.fixture.handler).set("themeMode", "\"dark\"")

        assertEquals(SyncOutcome.Done, phone.sync())

        val batch = server.requests.first()
        val sent = batch.novels.single()

        assertEquals("1 2 1 1 60000", listOf(batch.novels.size, sent.chapters.size, sent.categories.size,
            batch.preferences.size, sent.chapters.sumOf { it.durationAdd }).joinToString(" "))
        assertTrue(sent.favorite != null && server.novels.getValue("$SITE|${novel.url}").favorite != null)
        assertEquals(0L, phone.pending())
    }

    @Test
    fun aLostAnswerSendsTheSameBatchAndCountsTheReadingTimeOnce() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)

        phone.addNovel()
        readAndPosition(phone)
        server.loseNextAnswer = true

        assertEquals(SyncOutcome.Retry, phone.sync())
        assertEquals(SyncOutcome.Done, phone.sync())

        assertEquals(server.requests[0].batchId, server.requests[1].batchId)
        assertEquals(60_000L, server.novels.values.single().chapters.values.sumOf { it.duration })
        assertEquals(listOf(60_000L, 0L), listOf(
            phone.number("SELECT read_duration FROM history"),
            phone.number("SELECT read_duration_unsynced FROM history"),
        ))
    }

    @Test
    fun aChapterFinishedOnTwoDaysBeforeASyncTellsTheServerBothOnce() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)

        phone.addNovel()

        val chapter = phone.chapterRows().first().id
        val finish = { days: Int -> Instant.fromEpochMilliseconds(server.now()) - days.days }
        val finishes = listOf(finish(2), finish(1), finish(0))

        phone.finish(chapter, finishes[0])
        phone.finish(chapter, finishes[1])
        server.loseNextAnswer = true
        server.beforeAnswer = {
            server.beforeAnswer = {}
            phone.finish(chapter, finishes[2])
        }

        assertEquals(listOf(SyncOutcome.Retry, SyncOutcome.Done), listOf(phone.sync(), phone.sync()))

        val millis = finishes.map { it.toEpochMilliseconds() }
        val sent = server.requests.map { batch ->
            batch.novels.flatMap { it.chapters }.flatMap { it.finishes.orEmpty() }
        }

        assertEquals(millis, server.novels.values.single().chapters.values.flatMap { it.finishes })
        assertEquals(listOf(millis.take(2), millis.take(2), millis.takeLast(1)), sent.filter { it.isNotEmpty() })
        assertEquals(listOf(0L, 0L), listOf(phone.pending(), phone.number("SELECT count(*) FROM chapter_finish")))
    }

    @Test
    fun aWriteDuringThePushStaysMarkedAndKeepsItsValue() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val novel = phone.addNovel()
        val novels = NovelRepository(phone.fixture.handler)

        novels.update(NovelUpdate(novel.id) { notes = "first" })
        server.beforeAnswer = {
            server.beforeAnswer = {}
            novels.update(NovelUpdate(novel.id) { notes = "second" })
        }

        phone.sync()

        assertEquals("second", phone.novelRow().notes)
        assertEquals("second", server.novels.values.single().notes?.value)
        assertEquals(0L, phone.pending())
    }

    @Test
    fun anEqualStampConvergesOnTheGreaterDeviceId() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)

        phone.addNovel()
        phone.sync()
        tablet.sync()

        val at = server.now()

        listOf(phone, tablet).forEach { device ->
            device.execute("UPDATE novel SET user_notes = '${device.deviceId}', user_notes_modified_at = $at, " +
                "sync_dirty = 1, sync_version = sync_version + 1")
        }

        repeat(2) { listOf(phone, tablet).forEach { device -> device.sync() } }

        val greater = maxOf(phone.deviceId.lowercase(), tablet.deviceId.lowercase())

        assertEquals(listOf(greater, greater), listOf(phone, tablet).map { it.novelRow().notes.lowercase() })
    }

    @Test
    fun aStampFromAFastClockIsLoweredOnEveryDevice() = runTest {
        val now = 1_800_000_000_000L
        val server = FakeSyncServer({ now })
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)

        phone.addNovel()
        phone.execute("UPDATE novel SET user_notes = 'fast', user_notes_modified_at = ${now + HOUR_MILLIS}, " +
            "sync_dirty = 1, sync_version = sync_version + 1")
        phone.sync()
        tablet.sync()

        val stamps = listOf(phone, tablet).map { it.number("SELECT user_notes_modified_at FROM novel") }

        assertEquals(listOf(now, now), stamps)
        assertTrue(phone.fixture.profiles.session.value!!.hlc.last() <= now + TOLERANCE_MILLIS)
    }

    @Test
    fun aClearOfTheHistoryReachesTheOtherDevice() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)

        phone.addNovel()
        readAndPosition(phone)
        phone.sync()
        tablet.sync()

        assertTrue(tablet.number("SELECT count(*) FROM history WHERE read_at IS NOT NULL") == 1L)

        HistoryRepository(tablet.fixture.handler).deleteAllHistory()
        tablet.sync()
        phone.sync()

        assertEquals(0L, phone.number("SELECT count(*) FROM history WHERE read_at IS NOT NULL"))
    }

    @Test
    fun aMergeOfTwoWorksMovesTheLinkOfTheNovel() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)

        phone.addNovel()
        phone.sync()

        val absorbed = phone.number("SELECT server_novel_id FROM novel_link")!!

        server.mergeWorks(kept = 999, absorbed = absorbed)
        phone.sync()

        assertEquals(999L, phone.number("SELECT server_novel_id FROM novel_link"))
    }

    @Test
    fun twoCategoriesOfOneNameBecomeOneOnEveryDevice() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)

        phone.addNovel()
        phone.sync()
        tablet.sync()
        listOf(phone to "Fantasy", tablet to "fantasy").forEach { (device, name) ->
            val categories = CategoryRepository(device.fixture.handler)

            categories.insert(NewCategory(name, 0))
            NovelCategoryRepository(device.fixture.handler)
                .setNovelCategories(device.novelRow().id, listOf(categories.getAll().last().id))
        }

        repeat(2) { listOf(phone, tablet).forEach { device -> device.sync() } }

        val live = "SELECT uuid FROM category WHERE id > 0 AND deleted_at IS NULL"
        val member = "SELECT category.uuid FROM novel_category JOIN category ON category.id = category_id " +
            "WHERE member = 1"

        assertEquals(listOf(phone.text(live), phone.text(live)), listOf(tablet.text(live), tablet.text(member)))
        assertEquals(1L, tablet.number("SELECT count(*) FROM category WHERE id > 0 AND deleted_at IS NULL"))
    }

    @Test
    fun aPermanentRefusalIsKeptAndNotSentAgain() = runTest {
        val server = FakeSyncServer().apply { notesLimit = 3 }
        val phone = SyncDevice.open(server)
        val novel = phone.addNovel()

        NovelRepository(phone.fixture.handler).update(NovelUpdate(novel.id) { notes = "too long" })
        phone.sync()
        phone.sync()

        assertEquals(1L, phone.number("SELECT count(*) FROM sync_rejection WHERE retryable = 0"))
        assertTrue(server.requests.last().novels.isEmpty())
        assertEquals("too long", phone.novelRow().notes)
    }

    @Test
    fun aReadingTimeAnEarlierVersionCountedBelowZeroIsSentAsNoneAndSetBack() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)

        phone.addNovel()
        readAndPosition(phone)
        phone.execute("UPDATE history SET read_duration = -593463, read_duration_unsynced = -593463")
        phone.sync()

        assertEquals(0L, server.requests.first().novels.single().chapters.minOf { it.durationAdd })
        assertEquals(listOf(0L, 0L), listOf(
            phone.number("SELECT read_duration FROM history"),
            phone.number("SELECT read_duration_unsynced FROM history"),
        ))
    }

    @Test
    fun aClampedStampLeavesTheClockPastTheStampsTheSameAnswerPulled() = runTest {
        val now = 1_800_000_000_000L
        val server = FakeSyncServer({ now })
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)

        phone.addNovel()
        phone.sync()
        tablet.sync()
        tablet.execute("UPDATE novel SET user_notes = 'tablet', user_notes_modified_at = ${now + LATER_MILLIS}, " +
            "sync_dirty = 1, sync_version = sync_version + 1")
        tablet.sync()
        phone.execute("UPDATE novel SET user_chapter_flags = 1, user_chapter_flags_modified_at = " +
            "${now + HOUR_MILLIS}, sync_dirty = 1, sync_version = sync_version + 1")
        phone.sync()
        NovelRepository(phone.fixture.handler).update(NovelUpdate(phone.novelRow().id) { notes = "phone" })
        phone.sync()

        assertEquals("phone", server.novels.values.single().notes?.value)
    }

    @Test
    fun aResetPullsFromTheStartThenSendsEveryRowAgain() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)

        phone.addNovel()
        readAndPosition(phone)
        phone.sync()
        server.forgetBatches()
        server.novels.clear()

        val before = server.requests.size

        assertEquals(SyncOutcome.Done, phone.sync())

        val novel = server.novels.values.single()
        val afterReset = server.requests[before + 1]

        assertTrue(novel.favorite?.value != null && novel.chapters.values.any { it.read?.value == true })
        assertNull(afterReset.lastBatchId ?: afterReset.cursor)
        assertEquals(0L, phone.pending())
    }
}
