package com.novelrealm.mobile.core.database

import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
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
}
