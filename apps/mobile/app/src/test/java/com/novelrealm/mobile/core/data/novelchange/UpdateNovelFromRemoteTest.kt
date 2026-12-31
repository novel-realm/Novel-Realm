package com.novelrealm.mobile.core.data.novelchange

import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.catalogue.Source
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val OLD_COVER = "https://alpha.example.org/covers/old.jpg"

private const val NEW_COVER = "https://alpha.example.org/covers/new.jpg"

/** A site whose details give the novel the cover [cover]. */
private class CoverSite(private val cover: String) : Source {
    override val id = 1L
    override val name = "Covers"
    override val supportsLatest = false

    override suspend fun getPopularNovel(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getLatestUpdates(page: Int) = NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList) =
        NovelsPage(emptyList(), hasNextPage = false)

    override suspend fun getNovelUpdate(novel: SNovel, chapters: List<SChapter>, fetchDetails: Boolean,
        fetchChapters: Boolean): SNovelUpdate = SNovelUpdate(novel.copy(thumbnailUrl = cover), emptyList())

    override suspend fun getChapterText(chapter: SChapter): String = ""
}

/** Mihon's hook of the cover cache in updateMangaFromRemote: a new cover address drops the file of the old one. */
class UpdateNovelFromRemoteTest {

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun stored(rows: BrowseRowsFixture, customCover: String? = null): Novel {
        val novel = rows.browsed.networkToLocalNovel(networkNovel().copy(thumbnailUrl = OLD_COVER))

        rows.novels.update(NovelUpdate(novel.id) { this.customCover = customCover })

        return rows.novels.getNovelById(novel.id)
    }

    @Test
    fun aNewCoverDropsTheFileOfTheOldAndStampsTheChange() = runTest {
        val rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))
        val novel = stored(rows)
        val old = checkNotNull(rows.coverCache.getCoverFile(OLD_COVER)).also { it.writeText("old") }

        val updated = rows.updateNovelFromRemote(RemoteFetch(novel, CoverSite(NEW_COVER),
            fetchDetails = true))

        assertFalse(old.exists())
        assertEquals(NEW_COVER, updated.novel.thumbnailUrl)
        assertNotNull(updated.novel.coverLastModified)
    }

    @Test
    fun aManualRefreshInvalidatesACoverEvenAtTheSameAddress() = runTest {
        val rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))
        val novel = stored(rows)
        val old = checkNotNull(rows.coverCache.getCoverFile(OLD_COVER)).also { it.writeText("old") }

        val updated = rows.updateNovelFromRemote(RemoteFetch(novel, CoverSite(OLD_COVER),
            fetchDetails = true, manualFetch = true))

        assertFalse(old.exists())
        assertNotNull(updated.novel.coverLastModified)
    }

    @Test
    fun aCustomCoverKeepsItsPlaceWithoutAStampAndTheSameAddressKeepsItsFile() = runTest {
        val rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))
        val custom = stored(rows, customCover = "abc")
        val old = checkNotNull(rows.coverCache.getCoverFile(OLD_COVER)).also { it.writeText("old") }

        rows.updateNovelFromRemote(RemoteFetch(custom, CoverSite(OLD_COVER), fetchDetails = true))

        assertTrue(old.exists())

        val updated = rows.updateNovelFromRemote(RemoteFetch(custom, CoverSite(NEW_COVER),
            fetchDetails = true))

        assertFalse(old.exists())
        assertNull(updated.novel.coverLastModified)
    }
}
