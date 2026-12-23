package com.novelrealm.mobile.feature.updates.rows

import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.data.updates.UpdatesWithRelations
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

private val PARIS: ZoneId = ZoneId.of("Europe/Paris")

class UpdatesUiModelTest {

    private fun update(chapterId: Long, fetched: String = "2025-03-02T10:00:00Z") = UpdatesWithRelations(
        novelId = 1, novelTitle = "A River", chapterId = chapterId, chapterName = "Chapter $chapterId",
        chapterNumber = chapterId.toDouble(), scanlator = null, chapterUrl = "/chapter/$chapterId", read = false,
        bookmark = false,
        position = ChapterPosition.START, blockCount = 40, sourceId = 1, dateFetch = Instant.parse(fetched),
        coverData = NovelCover(1, 1, isNovelFavorite = true, url = null, lastModified = null))

    @Test
    fun eachDayOfTheUpdatesOpensWithAHeaderInTheLocalCalendar() {
        val late = UpdatesItem(update(1, "2025-03-02T23:30:00Z"))
        val morning = UpdatesItem(update(2, "2025-03-02T08:00:00Z"), selected = true)
        val sameDay = UpdatesItem(update(3, "2025-03-02T07:00:00Z"))

        assertEquals(listOf(
            UpdatesUiModel.Header(LocalDate.of(2025, 3, 3), late.update.dateFetch),
            UpdatesUiModel.Item(late),
            UpdatesUiModel.Header(LocalDate.of(2025, 3, 2), morning.update.dateFetch),
            UpdatesUiModel.Item(morning),
            UpdatesUiModel.Item(sameDay),
        ), listOf(late, morning, sameDay).toUpdatesUiModels(PARIS))
    }
}
