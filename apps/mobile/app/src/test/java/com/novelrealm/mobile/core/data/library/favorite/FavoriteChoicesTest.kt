package com.novelrealm.mobile.core.data.library.favorite

import com.novelrealm.mobile.core.data.novel.DuplicateNovel
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.database.networkNovel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val SOURCE_ID = 42L

class FavoriteChoicesTest {

    private val site = StoredSource(SOURCE_ID, "beta", "beta", "Beta", "en", installed = true)
    private val duplicate = DuplicateNovel(networkNovel("River", SOURCE_ID).copy(thumbnailUrl = null), chapterCount = 3)

    @Test
    fun aDuplicateIsDrawnUnderTheCoverTheMemberGaveIt() {
        val chosen = duplicate.copy(novel = duplicate.novel.copy(customCover = "sha"))

        assertEquals("sha", (chosen.toCard(site).cover as NovelCover).customCover)
        assertNull(duplicate.toCard(site).cover)
    }

    @Test
    fun theSourceOfADuplicateIsNamedElseItsKeyElseItsNumber() {
        val sources = listOf(site, site.copy(name = "", installed = false), null).map { duplicate.toCard(it).source }

        assertEquals(listOf("Beta" to true, "beta" to false, "42" to false), sources.map { it.name to it.installed })
    }
}
