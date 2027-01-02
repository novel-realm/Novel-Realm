package com.novelrealm.mobile.core.data.novellookup

import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val ORIGINAL = "archiveofourown"
private const val VARIANT = "archiveofourown-fr"

private fun site(key: String, language: String) = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = key,
    name = "Archive", language = language, baseUrl = "https://archiveofourown.org", kotlin = "ArchiveOfOurOwn")

private val CATALOG = ExtensionCatalog.EMPTY.copy(revision = 1,
    sites = listOf(site(ORIGINAL, "en"), site(VARIANT, "fr")), families = mapOf(VARIANT to ORIGINAL))

class NetworkToLocalNovelTest {

    private fun interactor(fixture: DatabaseFixture) =
        NetworkToLocalNovel(NovelRepository(fixture.handler), SourceRepository(fixture.handler))

    @Test
    fun aListedNovelLeavesTheDetailsOfALibraryNovelAsTheyAre() = runTest {
        val fixture = DatabaseFixture.open()
        val stored = fixture.novel()

        val listed = interactor(fixture)(networkNovel().copy(title = "Renamed by the site"))

        assertEquals(stored.id, listed.id)
        assertEquals("A River", NovelRepository(fixture.handler).getNovelById(stored.id).title)
    }

    @Test
    fun aListedNovelRefreshesTheDetailsOfANovelOutsideTheLibrary() = runTest {
        val fixture = DatabaseFixture.open()

        val browsed = fixture.novel(favorite = false)

        interactor(fixture)(networkNovel().copy(title = "Renamed by the site"))

        assertEquals("Renamed by the site", NovelRepository(fixture.handler).getNovelById(browsed.id).title)
    }

    @Test
    fun aNovelOfALanguageVariantIsStoredUnderItsFamily() = runTest {
        val fixture = DatabaseFixture.open()

        SourceRepository(fixture.handler).store(CATALOG.rows())

        val fromVariant = interactor(fixture)(networkNovel(sourceId = HttpSource.generateId(VARIANT)))
        val fromOriginal = interactor(fixture)(networkNovel(sourceId = HttpSource.generateId(ORIGINAL)))

        assertEquals(HttpSource.generateId(ORIGINAL), fromVariant.source)
        assertEquals(fromVariant.id, fromOriginal.id)
        assertEquals(HttpSource.generateId(VARIANT), fromOriginal.listedBy)
    }

    @Test
    fun aLibraryNovelLearnsTheVariantThatListsItAgain() = runTest {
        val fixture = DatabaseFixture.open()
        val variant = HttpSource.generateId(VARIANT)

        SourceRepository(fixture.handler).store(CATALOG.rows())

        val stored = fixture.novel(sourceId = HttpSource.generateId(ORIGINAL))

        interactor(fixture)(networkNovel(sourceId = variant))

        assertEquals(variant, NovelRepository(fixture.handler).getNovelById(stored.id).variant)
        assertEquals(variant, LibraryRepository(fixture.handler).getLibraryNovel().single().novel.listedBy)
    }
}
