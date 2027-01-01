package com.novelrealm.mobile.core.data.communitybook

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.NovelRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val ROYAL_ROAD = HttpSource.generateId("royalroad")

class ResolveNovelRefTest {

    /** The servers' novels the resolver asked for by their bare id, when a payload carried no locator. */
    private val located = mutableListOf<Long>()

    private fun resolver(fixture: DatabaseFixture, locate: NovelRefResponse? = null) =
        ResolveNovelRef(CommunityBookRepository(fixture.handler, NovelWriteLocks())) { id ->
            located += id
            locate
        }

    private suspend fun DatabaseFixture.stored(url: String, sourceId: Long = ROYAL_ROAD): Novel =
        NovelRepository(handler).insertNetworkNovel(listOf(networkNovel("Stored $url", sourceId, url))).single()

    private suspend fun DatabaseFixture.link(novelId: Long) =
        handler.await { novel_linkQueries.getLink(novelId).awaitAsOneOrNull() }

    @Test
    fun aLocatorOfAnEditionTheLinkLaneKnowsOpensItsNovelWhateverItsAddress() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.stored("/fiction/elsewhere")
        fixture.linkNovel(novel.id, serverNovelId = 7, serverEditionId = 7)

        assertEquals(novel.id, resolver(fixture).await(novelRefResponse(7)))
    }

    @Test
    fun aLocatorFindsItsNovelByItsAddressAndLinksIt() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.stored("/fiction/7")

        val resolved = resolver(fixture).await(novelRefResponse(7))

        assertEquals(novel.id, resolved)
        assertEquals(listOf(7L, 7L), fixture.link(novel.id)?.let { listOf(it.server_novel_id, it.server_edition_id) })
    }

    @Test
    fun aLocatorOfALanguageVariantFindsTheNovelUnderTheSourceOfItsFamily() = runTest {
        val fixture = DatabaseFixture.open()
        val family = HttpSource.generateId("archiveofourown")
        fixture.handler.write {
            database.sourceQueries.upsert(HttpSource.generateId("archiveofourown-fr"), "archiveofourown-fr",
                "archiveofourown", "Archive of Our Own", "fr", true)
        }

        val novel = fixture.stored("/works/9", family)
        val ref = novelRefResponse(9).copy(source = "archiveofourown-fr", address = "/works/9", language = "fr")

        assertEquals(novel.id, resolver(fixture).await(ref))
    }

    @Test
    fun aLocatorOfANovelThePhoneNeverSawMakesItOnceFromTheLocator() = runTest {
        val fixture = DatabaseFixture.open()
        val resolver = resolver(fixture)
        val ref = novelRefResponse(11, "Kill the Sun", cover = "https://img.test/sun.jpg")

        val made = resolver.await(ref)
        val again = resolver.await(ref)
        val novel = NovelRepository(fixture.handler).getNovelById(made)

        assertEquals(made, again)
        assertEquals(listOf(ROYAL_ROAD, "/fiction/11", "Kill the Sun", "https://img.test/sun.jpg"),
            listOf(novel.source, novel.url, novel.title, novel.thumbnailUrl))
        assertFalse(novel.initialized)
        assertNull(novel.favoriteAt)
    }

    @Test
    fun anEditionTheMemberDoesNotReadOpensItsOwnNovelAndTheBareWorkOpensTheMembers() = runTest {
        val fixture = DatabaseFixture.open()
        val read = fixture.stored("/fiction/7")
        fixture.linkNovel(read.id, serverNovelId = 7, serverEditionId = 70)

        val other = novelRefResponse(7).copy(editionId = 71, address = "/fiction/7-other", language = "fr")
        val resolver = resolver(fixture)

        val opened = resolver.await(other)

        assertNotEquals(read.id, opened)
        assertEquals(read.id, resolver.await(CommunityNovel(7)))
        assertEquals(70L, fixture.link(read.id)?.server_edition_id)
        assertEquals(emptyList<Long>(), located)
    }

    @Test
    fun aSiteThePhoneDoesNotKnowBecomesAStubThatHoldsTheNovel() = runTest {
        val fixture = DatabaseFixture.open()
        val ref = novelRefResponse(12).copy(source = "unknownsite", address = "/n/12")

        val novel = NovelRepository(fixture.handler).getNovelById(resolver(fixture).await(ref))
        val stub = fixture.handler.await { sourceQueries.findByKey("unknownsite").awaitAsOneOrNull() }

        assertEquals(HttpSource.generateId("unknownsite"), novel.source)
        assertEquals(listOf("unknownsite", false), listOf(stub?.family, stub?.installed))
    }

    @Test
    fun aNovelNamedByItsSiteAndAddressOpensTheStoredOneElseIsMadeUnlinked() = runTest {
        val fixture = DatabaseFixture.open()
        val stored = fixture.stored("/fiction/15")
        val opener = CommunityBookOpener(resolver(fixture), ResolveChapterRef(
            CommunityBookRepository(fixture.handler, NovelWriteLocks()), resolver(fixture)))

        val found = opener.open(SiteNovel("royalroad", "/fiction/15", "Shelved"))
        val made = opener.open(SiteNovel("royalroad", "/fiction/16", "Not reported yet", "https://img.test/16.jpg"))
        val novel = NovelRepository(fixture.handler).getNovelById((made as OpenedBook.Novel).novelId)

        assertEquals(OpenedBook.Novel(stored.id), found)
        assertEquals(listOf(ROYAL_ROAD, "/fiction/16", "Not reported yet", "https://img.test/16.jpg"),
            listOf(novel.source, novel.url, novel.title, novel.thumbnailUrl))
        assertNull(fixture.link(novel.id))
        assertEquals(emptyList<Long>(), located)
    }

    @Test
    fun aBareIdTheLinkLaneDoesNotKnowAsksTheServerForItsLocator() = runTest {
        val fixture = DatabaseFixture.open()

        val found = resolver(fixture, novelRefResponse(13)).await(CommunityNovel(13))
        val missing = resolver(fixture).await(CommunityNovel(14))

        assertEquals(listOf(13L, 14L), located)
        assertEquals(found, resolver(fixture).await(novelRefResponse(13)))
        assertNull(missing)
    }
}
