package com.novelrealm.mobile.core.data.sheetreport

import com.novelrealm.client.model.ReportedChapterResponse
import com.novelrealm.client.model.SheetChapterRequest
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import java.math.BigDecimal
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val JANUARY_FIRST_2026 = 1_767_225_600_000L
private const val OLD_WORK = 7L

private fun sheetOf(novel: Novel, chapters: List<Chapter> = emptyList()) = SourceSheet("alpha", "en", novel, chapters)

private fun novel(title: String = "A", cover: String? = null, author: String? = null) =
    networkNovel(title, url = "/novels/a").copy(thumbnailUrl = cover, author = author)

// The site lists its newest chapter first: the highest source order is the oldest.
private fun chapter(url: String, order: Long, name: String = url, number: Double = -1.0) =
    networkChapter(novelId = 1, index = 0).copy(url = url, name = name, chapterNumber = number, sourceOrder = order)

class SheetRequestsTest {

    @Test
    fun theFieldsOfTheNovelKeepWithinTheLimitsOfTheServer() {
        val novel = novel("T".repeat(300), cover = "http://alpha.example.org/c.jpg", author = " ")

        val request = sheetOf(novel).requests().single()

        assertEquals(255, request.title.length)
        assertNull(request.author)
        assertNull(request.coverUrl)
        assertNull(request.joinWorkId)
    }

    @Test
    fun aCoverWithoutSchemeIsAskedInHttps() {
        val novel = novel(cover = "//alpha.example.org/c.jpg")

        val request = sheetOf(novel).requests().single()

        assertEquals("https://alpha.example.org/c.jpg", request.coverUrl)
        assertEquals(emptyList<SheetChapterRequest>(), request.chapters)
    }

    @Test
    fun aChapterGoesOldestFirstItsNumberRoundedToTwoDecimalsAndItsDateAsAnInstant() {
        val chapters = listOf(chapter("/c/2", 0, " ", 12.345),
            chapter("/c/1", 1, "One").copy(dateUpload = Instant.fromEpochMilliseconds(JANUARY_FIRST_2026)))

        val sent = sheetOf(novel(), chapters).requests().single().chapters

        assertEquals(listOf("/c/1", "/c/2"), sent.map { it.address })
        assertNull(sent.first().number)
        assertEquals("2026-01-01T00:00:00Z", sent.first().publishedAt)
        assertEquals(BigDecimal("12.35"), sent.last().number)
        assertNull(sent.last().name)
        assertNull(sent.last().publishedAt)
    }

    @Test
    fun aListPastTheLimitOfAnEditionKeepsItsOldestChaptersInCallsOfTwoThousand() {
        val chapters = (20_001 downTo 1).map { chapter("/c/$it", 20_001L - it, "Chapter $it", it.toDouble()) }

        val calls = sheetOf(novel(), chapters).requests()

        assertEquals(10, calls.size)
        assertTrue(calls.all { it.chapters.size == 2_000 && it.title == "A" })
        assertEquals("/c/20000", calls.last().chapters.last().address)
    }

    @Test
    fun theRowsOfThePhoneGoInReadingOrderWhateverOrderTheyComeIn() {
        val chapters = listOf(chapter("/c/2", 1), chapter("/c/3", 0), chapter("/c/1", 2))

        val sent = sheetOf(novel(), chapters).requests().single().chapters

        assertEquals(listOf("/c/1", "/c/2", "/c/3"), sent.map { it.address })
    }

    @Test
    fun aNovelMigratedFromAWorkJoinsItOnEveryCallOfItsReport() {
        val chapters = (2_001 downTo 1).map { chapter("/c/$it", 2_001L - it) }

        val calls = sheetOf(novel(), chapters).copy(joinWorkId = OLD_WORK).requests()

        assertEquals(listOf(OLD_WORK, OLD_WORK), calls.map { it.joinWorkId })
    }

    @Test
    fun aDecimalGoesOnTheWireAsANumberDigitForDigit() {
        val json = Json { serializersModule = SerializersModule { contextual(DecimalNumberSerializer) } }

        val written = json.encodeToString(SheetChapterRequest.serializer(),
            SheetChapterRequest("/c/1", number = BigDecimal("12.50")))

        assertTrue(written.contains("\"number\":12.50"))
        assertEquals(BigDecimal("12.50"), json.decodeFromString(SheetChapterRequest.serializer(), written).number)
    }

    @Test
    fun theAnswersGiveTheIdOfEachChapterByTheAddressTheServerKeeps() {
        val answers = listOf(
            SheetReportResponse(1, listOf(ReportedChapterResponse("/c/1", 1, 100, null)), true, 30, 12),
            SheetReportResponse(1, listOf(ReportedChapterResponse("/c/2", 2, 101, null)), false, 30, 12),
        )

        val sheet = answers.reportedSheet()

        assertEquals(100L, sheet.chapterIdOf("https://alpha.example.org/c/1"))
        assertEquals(101L, sheet.chapterIdOf("/c/2"))
        assertNull(sheet.chapterIdOf("/c/3"))
    }

    @Test
    fun anAddressIsNamedWithoutTheSchemeAndHostTheServerStrips() {
        assertEquals("/", addressOf("HTTPS://alpha.example.org"))
        assertEquals("/c/1?page=2", addressOf("http://alpha.example.org/c/1?page=2"))
        assertEquals("alpha://c/1", addressOf("alpha://c/1"))
        assertEquals("/c/1", addressOf("//alpha.example.org/c/1"))
        assertEquals("/?c=1", addressOf("https://alpha.example.org?c=1"))
    }
}
