package com.novelrealm.mobile.core.data.chaptersync

import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import com.novelrealm.mobile.core.database.Chapter as ChapterRow

/** The time the lists of these tests start at: a day after the seeded chapters were fetched. */
val FLOW_START: Instant = SEED_TIME + 1.days

/** The interactors of the chapter sync on [fixture], all writing under one set of locks. */
class ChapterSyncHarness(val fixture: DatabaseFixture, pageInterval: Duration = Duration.ZERO) {

    /** The time the next list starts at. */
    var startsAt: Instant = FLOW_START

    val clock = object : Clock {
        override fun now(): Instant = startsAt
    }

    val preferences = LibraryPreferences(InMemoryPreferenceStore())

    /** The addresses of the chapters whose text is downloaded, which the sync asks about. */
    val downloadedUrls = mutableSetOf<String>()
    val novels = NovelRepository(fixture.handler)
    val chapters = ChapterRepository(fixture.handler)
    val chapterList = ChapterListRepository(fixture.handler)
    private val locks = NovelWriteLocks()
    private val updateNovel = UpdateNovel(novels, FetchInterval(GetChaptersByNovelId(chapters)), clock)

    val sync = SyncChaptersWithSource(novels, chapterList, updateNovel, locks,
        ChapterSyncOptions(preferences, pageInterval, clock) { _, rows ->
            rows.filter { it.url in downloadedUrls }.mapTo(HashSet()) { it.id }
        })
    val insertServerChapters = InsertServerChapters(novels, chapterList, locks, clock)

    suspend fun list(novel: Novel, source: PagedSource) = sync.await(ChapterSyncInput(novel, source))

    /** Marks [novel]'s site list complete since [SEED_TIME], as a novel listed before. */
    suspend fun listedBefore(novel: Novel): Novel {
        novels.update(NovelUpdate(novel.id) { chapterListCompleteAt = SEED_TIME })

        return novels.getNovelById(novel.id)
    }

    /** Every row of [novelId], the chapters the site stopped listing included, by address. */
    fun rows(novelId: Long): Map<String, ChapterRow> =
        fixture.database.chapterQueries.getAllChaptersByNovelId(novelId).executeAsList().associateBy { it.remote_url }
}
