package com.novelrealm.mobile.core.data.communitypick

import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CommunityPickRepositoryTest {

    @Test
    fun theReadsOfThePickersListThePhonesNovelsChaptersAndShelves() = runTest {
        val fixture = DatabaseFixture.open()
        val picks = CommunityPickRepository(fixture.handler)
        val tides = fixture.readNovel("Les Marées", 3, read = 2)
        val kept = fixture.readNovel("Gardé", 1)
        fixture.readNovel("Parcouru", 1, favorite = false)
        fixture.shelf("À lire", listOf(kept.novel.id), serverId = 4)

        val opened = fixture.readNovel("Opened", 1, favorite = false)
        NovelRepository(fixture.handler).update(NovelUpdate(opened.novel.id) { lastOpenedAt = SEED_TIME })

        val novels = picks.novels()

        assertEquals(listOf(tides.novel.id, opened.novel.id, kept.novel.id), novels.map { it.novelId })
        assertEquals(tides.chapter(2).id, picks.readerChapter(tides.novel.id))
        assertEquals(listOf(kept.novel.id, tides.novel.id).toSet(),
            novels.filter { it.artwork.isNovelFavorite }.map { it.novelId }.toSet())
        assertEquals(listOf(PickShelf(1, "À lire", 0, 4, 1)), picks.shelves().map { it.copy(categoryId = 1,
            position = 0) })
    }

    @Test
    fun aShelfWithoutItsServerIdFlushesTheSyncOnceAndIsLeftOut() = runTest {
        val fixture = DatabaseFixture.open()
        var flushes = 0
        fixture.shelf("Synchronisée", emptyList(), serverId = 4)
        fixture.shelf("Nouvelle", emptyList())

        val shelves = SharedShelves(CommunityPickRepository(fixture.handler)) { flushes++ }.await()

        assertEquals(listOf("Synchronisée"), shelves.map { it.name })
        assertEquals(1, flushes)
    }
}
