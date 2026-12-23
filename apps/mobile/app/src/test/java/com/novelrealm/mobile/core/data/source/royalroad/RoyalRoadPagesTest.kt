package com.novelrealm.mobile.core.data.source.royalroad

import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.recorded
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE = "https://www.royalroad.com"

private fun chapterScript(chapters: String) = """<script>window.chapters = $chapters;</script>"""

/** The numbers of the chapters titled [titles], oldest first, as the page of a fiction lists them. */
private fun listedNumbers(titles: List<String>): List<Float> {
    val entries = titles.mapIndexed { place, title -> """{"id":${place + 1},"title":"$title","order":$place}""" }
    val page = Jsoup.parse(chapterScript(entries.joinToString(",", "[", "]")), BASE)

    return chaptersOf(page, "/fiction/3").map { it.chapterNumber }.asReversed()
}

class RoyalRoadPagesTest {

    @Test
    fun aFictionIsKeptByItsIdWhateverFollowsIt() {
        assertEquals("/fiction/21", fictionPathOf("/fiction/21/a-title"))
        assertEquals("/fiction/21", fictionPathOf("/fiction/21/a-title/chapter/7/a-chapter"))
        assertEquals("/fiction/21", fictionPathOf("/fiction/21"))
        assertNull(fictionPathOf("/fiction/chapter/7"))
        assertNull(fictionPathOf("/fictions/best-rated"))
        assertNull(fictionPathOf("/fiction/21x"))
    }

    @Test
    fun theLastPageOfAListHasNoNextPage() {
        val page = Jsoup.parse(recorded("royalroad/popular.html"), BASE)
        val last = listingOf(Jsoup.parse(recorded("royalroad/last.html"), BASE), 1370)

        assertTrue(listingOf(page, 1369).hasNextPage)
        assertFalse(listingOf(page, 1370).hasNextPage)
        assertFalse(listingOf(Jsoup.parse("<div></div>", BASE), 1).hasNextPage)
        assertFalse(last.hasNextPage)
        assertEquals(listOf("/fiction/900109"), last.novels.map { it.url })
    }

    @Test
    fun theStatusOfAFictionReadsTheWordsOfTheSite() {
        val card = { label: String ->
            """<div class="fiction-list-item"><h2 class="fiction-title"><a href="/fiction/3/x">X</a></h2>""" +
                """<span class="label">Fan Fiction</span><span class="label"> $label </span></div>"""
        }

        val statuses = listOf("STUB", "DROPPED", "HIATUS", "Ongoing", "Original").map { label ->
            listingOf(Jsoup.parse(card(label), BASE), 1).novels.single().status
        }

        assertEquals(
            listOf(SNovel.Status.LICENSED, SNovel.Status.CANCELLED, SNovel.Status.ON_HIATUS, SNovel.Status.ONGOING,
                SNovel.Status.UNKNOWN),
            statuses,
        )
    }

    @Test
    fun aPageOfAFictionWithoutItsTitleIsAPageTheSiteChanged() {
        val failure = runCatching { detailsOf(Jsoup.parse("""<div class="fic-header"></div>""", BASE), "/fiction/3") }

        assertTrue(failure.exceptionOrNull() is PageChangedException)
    }

    @Test
    fun theChapterListIsReadPastTheBracketsOfItsTitles() {
        val chapters = """[{"id":2,"title":"A ]; [ \"tricky\" \\ title","order":0}]"""
        val document = Jsoup.parse(chapterScript(chapters) + """<script>window.volumes = [];</script>""", BASE)

        val read = chaptersOf(document, "/fiction/3")

        assertEquals(listOf("""A ]; [ "tricky" \ title"""), read.map { it.name })
        assertEquals(listOf("/fiction/3/chapter/2"), read.map { it.url })
    }

    @Test
    fun aChapterWithoutAnIdIsLeftOutAndTheOthersOfAFictionWithoutNumberedTitlesTakeTheirPlace() {
        val chapters = """[{"title":"No id","order":0},{"id":5,"title":"No number","isUnlocked":true}]"""

        val read = chaptersOf(Jsoup.parse(chapterScript(chapters), BASE), "/fiction/3")

        assertEquals(listOf("No number"), read.map { it.name })
        assertEquals(1f, read.single().chapterNumber)
        assertFalse(read.single().isLocked)
        assertEquals(listOf(1f, 2f, 3f), listedNumbers(listOf("The Beginning", "Dust", "Ashes")))
    }

    @Test
    fun theNumberOfAChapterIsTheOneItsTitleGivesSoThatDeletingAnotherKeepsIt() {
        val listed = listOf("1. Arrival", "Announcement", "2. The Gate", "3. The Keep")

        assertEquals(listOf(1f, 1.01f, 2f, 3f), listedNumbers(listed))
        assertEquals(listOf(1f, 2f, 3f), listedNumbers(listed - "Announcement"))
        assertEquals(listOf(1f, 2f, 3f, 4f), listedNumbers(listed - "Announcement" + "4. The Tower"))
    }

    @Test
    fun aChapterWhoseTitleGivesNoGreaterNumberFollowsTheOneBefore() {
        val titles = listOf("Prologue", "Chapter 50: The End of a Book", "Book 2, Chapter 1", "Epilogue")

        assertEquals(listOf(0.01f, 50f, 50.01f, 50.02f), listedNumbers(titles))
    }

    @Test
    fun anEmptyListOfTiersLeavesAChapterOpen() {
        val chapters = """[{"id":1,"subscriptionTiers":[]},{"id":2,"subscriptionTiers":{"tier":1}}]"""

        val read = chaptersOf(Jsoup.parse(chapterScript(chapters), BASE), "/fiction/3")

        assertEquals(listOf(true, false), read.map { it.isLocked })
    }

    @Test
    fun aPageWithoutItsChapterListOrWithABrokenOneIsAPageTheSiteChanged() {
        val missing = runCatching { chaptersOf(Jsoup.parse("<script>window.volumes = [];</script>", BASE), "/f") }
        val broken = runCatching { chaptersOf(Jsoup.parse(chapterScript("""[{"id":"x"}]"""), BASE), "/f") }
        val unclosed = runCatching { chaptersOf(Jsoup.parse("""<script>window.chapters = [{"id":1}""", BASE), "/f") }

        assertTrue(missing.exceptionOrNull() is PageChangedException)
        assertTrue(broken.exceptionOrNull() is PageChangedException)
        assertTrue(unclosed.exceptionOrNull() is PageChangedException)
    }

    @Test
    fun aFictionTheSiteDeemsNotFamilyFriendlyIsMarkedMature() {
        val page = { friendly: Boolean ->
            """<script type="application/ld+json">{"@type":"Book","isFamilyFriendly":$friendly}</script>""" +
                """<div class="fic-header"><h1>A Title</h1></div><div class="fiction-info"><span class="tags">""" +
                """<a class="fiction-tag" href="/fictions/search?tagsAdd=drama">Drama</a></span></div>"""
        }

        assertEquals(listOf("Drama", "Mature"), detailsOf(Jsoup.parse(page(false), BASE), "/fiction/3").genres)
        assertEquals(listOf("Drama"), detailsOf(Jsoup.parse(page(true), BASE), "/fiction/3").genres)
    }
}
