package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.source.novel.SNovel
import org.junit.Assert.assertEquals
import org.junit.Test

private const val HOME = "https://lumiere.test/"

class PluginRowsTest {

    private fun opened(path: String, page: String? = null) =
        PluginNovel(name = "Moon", path = path, page = page).row().let { addressOf(HOME, it.url, it.memo) }

    @Test
    fun aNovelOpensAtItsPathOnTheSiteUnlessItsProgramOrItsPathSaysWhere() {
        assertEquals("https://lumiere.test/novel/moon", opened("novel/moon"))
        assertEquals("https://lumiere.test/read?id=4", opened("4", page = "https://lumiere.test/read?id=4"))
        assertEquals("https://other.test/moon", opened("https://other.test/moon"))
        assertEquals("https://other.test/moon", opened("//other.test/moon"))
    }

    @Test
    fun theDetailsKeepTheAddressAndTheTitleTheNovelWasFoundUnder() {
        val found = SNovel(url = "novel/moon", title = "Moon")
        val details = PluginNovel(path = "novel/moon-2", status = "On Hiatus", genres = "Drama, ,Magic").details(found)

        assertEquals("novel/moon" to "Moon", details.url to details.title)
        assertEquals(SNovel.Status.ON_HIATUS to listOf("Drama", "Magic"), details.status to details.genres)
    }

    @Test
    fun aGenreTheSiteRepeatsIsKeptOnce() {
        assertEquals(listOf("Alpha", "Revenge"), PluginNovel(genres = "Alpha, Revenge,Alpha").row().genres)
    }

    @Test
    fun aChapterWithoutATitleIsNamedAfterTheEndOfItsAddress() {
        assertEquals("chapter-12", PluginChapter(name = " ", path = "novel/moon/chapter-12/").row().name)
    }
}
