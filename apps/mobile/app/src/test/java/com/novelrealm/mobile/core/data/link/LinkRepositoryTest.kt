package com.novelrealm.mobile.core.data.link

import app.cash.turbine.test
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkRepositoryTest {

    @Test
    fun finishingAnEditionRequiresACompleteListingAndEveryChapterEvenWhenFiltered() = runTest {
        val fixture = DatabaseFixture.open()
        val book = fixture.novel()
        val links = LinkRepository(fixture.handler)
        val chapters = fixture.chapters(book.id, 2)
        val marks = ChapterRepository(fixture.handler)
        links.setNovelIds(book.id, 7, 70)
        marks.setRead(chapters.map { it.id }, true)

        marks.finishedEdition(7).test {
            assertFalse(awaitItem())
            NovelRepository(fixture.handler).update(NovelUpdate(book.id) {
                chapterListCompleteAt = SEED_TIME
                chapterFlags = Novel.CHAPTER_SHOW_READ
            })

            assertTrue(awaitItem())
            marks.setRead(listOf(chapters.last().id), false)
            assertFalse(awaitItem())
            ChapterListRepository(fixture.handler).updateFromRemote(
                ChapterListChange(removedIds = listOf(chapters.last().id), removedAt = SEED_TIME))
            assertTrue(awaitItem())
        }
    }

    @Test
    fun aNovelLinkKeepsItsIdsTheNewestChapterAndItsFigures() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val links = LinkRepository(fixture.handler)
        val figures = NovelFigures(4.5, 12, 40, SEED_TIME)

        assertNull(links.getNovelLink(novel.id))

        links.setNovelIds(novel.id, serverNovelId = 7, serverEditionId = 70)
        links.advanceKnownChapter(novel.id, 900)
        links.advanceKnownChapter(novel.id, 800)
        links.saveLookup(novel.id, null, figures)

        val expected = NovelLink(novel.id, 7, 70, 900, figures)

        assertEquals(expected, links.getNovelLink(novel.id))
        assertEquals(expected, links.getNovelLinkByServerEdition(70))
    }

    @Test
    fun aRatingReadFromTheReviewsReplacesTheOneOfEveryLinkedNovelAndNothingElse() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val links = LinkRepository(fixture.handler)

        links.saveLookup(novel.id, ServerIds(7, 70), NovelFigures(4.5, 12, 40, SEED_TIME))
        links.setRating(serverNovelId = 7, rating = 5.0, count = 13)
        links.setRating(serverNovelId = 8, rating = 1.0, count = 1)

        assertEquals(NovelFigures(5.0, 13, 40, SEED_TIME), links.getNovelLink(novel.id)?.figures)
    }

    @Test
    fun aMergeOnTheServerMovesTheLinksOfTheAbsorbedNovel() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val links = LinkRepository(fixture.handler)

        links.setNovelIds(novel.id, serverNovelId = 7, serverEditionId = 70)
        links.remapServerNovel(absorbed = 7, kept = 3)

        assertEquals(3L, links.getNovelLink(novel.id)?.serverNovelId)
    }

    @Test
    fun chapterLinksAreReplacedByTheNewestTheServerGives() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.chapters(fixture.novel().id, 2)
        val links = LinkRepository(fixture.handler)

        links.setChapterLinks(chapters.map { ChapterLink(it.id, 100 + it.id, it.id) })
        links.setChapterLinks(listOf(ChapterLink(chapters[0].id, 555, null)))

        val second = chapters[1].id

        assertEquals(
            setOf(ChapterLink(chapters[0].id, 555, null), ChapterLink(second, 100 + second, second)),
            links.getChapterLinks(chapters[0].novelId).toSet(),
        )
    }
}
