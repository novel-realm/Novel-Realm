package com.novelrealm.mobile.core.database

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sync.SyncedPreferenceRepository
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val VARIANT = 9L

class SchemaMigrationGateTest {

    /** A library of the first version, whose novels do not say which language variant listed them. */
    @Test
    fun theLibraryOfTheFirstVersionKeepsItsNovelsAndLearnsTheirVariant() = runTest {
        val fixture = DatabaseFixture.open()
        val stored = fixture.novel()

        fixture.driver.execute(null, "ALTER TABLE novel DROP COLUMN remote_variant_id", 0).await()
        Database.Schema.migrate(fixture.driver, 1, 2).await()

        val novels = NovelRepository(fixture.handler)

        assertEquals(stored, novels.getNovelById(stored.id))
        assertEquals(stored, LibraryRepository(fixture.handler).getLibraryNovel().single().novel)

        novels.insertNetworkNovel(listOf(networkNovel().copy(variant = VARIANT)))

        assertEquals(VARIANT, novels.getNovelById(stored.id).listedBy)
    }

    /** A library of the second version, which holds the last finish of each chapter alone. */
    @Test
    fun aFinishTheSecondVersionHadNotSentStaysToSendAfterTheChapterIsFinishedAgain() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = ChapterRepository(fixture.handler)
        val (unsent, sent) = fixture.chapters(fixture.novel().id, 2)

        listOf(unsent, sent).forEach { chapters.update(ChapterUpdate(it.id) { finishedAt = SEED_TIME }) }
        fixture.driver.execute(null, "UPDATE chapter SET sync_dirty = 0 WHERE id = ${sent.id}", 0).await()
        fixture.driver.execute(null, "DROP TABLE chapter_finish", 0).await()
        Database.Schema.migrate(fixture.driver, 2, 3).await()
        chapters.update(ChapterUpdate(unsent.id) { finishedAt = SEED_TIME + 1.days })

        val finishes = fixture.handler.await { chapter_finishQueries.getAll().awaitAsList() }

        assertEquals(listOf(SEED_TIME, SEED_TIME + 1.days).map { unsent.id to it.toEpochMilliseconds() },
            finishes.map { it.chapter_id to it.finished_at })
    }

    /** An accent chosen without a network in the second version, which this one no longer sends. */
    @Test
    fun aSettingTheAppNoLongerHasStopsWaitingForTheSync() = runTest {
        val fixture = DatabaseFixture.open()
        val preferences = SyncedPreferenceRepository(fixture.handler)

        preferences.set("accent", "\"violet\"")
        preferences.set("themeMode", "\"DARK\"")
        fixture.driver.execute(null, "DROP TABLE chapter_finish", 0).await()
        Database.Schema.migrate(fixture.driver, 2, 3).await()

        assertEquals(setOf("themeMode"), preferences.getAll().keys)
        assertEquals(1L, fixture.handler.await { sync_statusQueries.countUnsent().awaitAsOne() }.pending)
    }

    @Test
    fun theThirdVersionGainsAnEmptyQuoteCacheWithoutChangingTheLibrary() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()

        fixture.driver.execute(null, "DROP TABLE chapter_quote", 0).await()
        Database.Schema.migrate(fixture.driver, 3, 4).await()
        fixture.database.chapter_quoteQueries.keep(12L, 15L, "words")

        assertEquals(novel, NovelRepository(fixture.handler).getNovelById(novel.id))
        assertEquals(listOf("words"), fixture.database.chapter_quoteQueries.inChapter(15L).awaitAsList())
    }
}
