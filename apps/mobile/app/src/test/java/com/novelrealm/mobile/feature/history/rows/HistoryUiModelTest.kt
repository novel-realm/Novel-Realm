package com.novelrealm.mobile.feature.history.rows

import com.novelrealm.mobile.core.data.history.HistoryWithRelations
import com.novelrealm.mobile.core.data.novel.NovelCover
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

private val PARIS: ZoneId = ZoneId.of("Europe/Paris")

class HistoryUiModelTest {

    private fun reading(id: Long, readAt: String) = HistoryWithRelations(id, chapterId = id, novelId = id,
        title = "N$id", chapterNumber = 1.0, readAt = Instant.parse(readAt), readDuration = 0,
        coverData = NovelCover(id, sourceId = 1, isNovelFavorite = true, url = null, lastModified = null))

    @Test
    fun eachDayOfTheReadingsOpensWithAHeaderInTheLocalCalendar() {
        // 23:30 in UTC is already the next day in Paris
        val late = reading(1, "2025-03-02T23:30:00Z")
        val evening = reading(2, "2025-03-02T20:00:00Z")
        val earlier = reading(3, "2025-03-01T08:00:00Z")

        val rows = listOf(late, evening, earlier).toHistoryUiModels(PARIS)

        assertEquals(listOf(
            HistoryUiModel.Header(LocalDate.of(2025, 3, 3), late.readAt),
            HistoryUiModel.Item(late),
            HistoryUiModel.Header(LocalDate.of(2025, 3, 2), evening.readAt),
            HistoryUiModel.Item(evening),
            HistoryUiModel.Header(LocalDate.of(2025, 3, 1), earlier.readAt),
            HistoryUiModel.Item(earlier),
        ), rows)

        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }
}
