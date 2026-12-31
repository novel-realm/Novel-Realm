package com.novelrealm.mobile.app.attachment

import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AttachmentChaptersTest {
    @Test
    fun aReadingHistoryGrowsPageByPageUntilTheEditionIsComplete() = runTest {
        val all = (1..27).map { networkChapter(1, it) }
        val rows = MutableStateFlow(all.take(4))
        val received = networkNovel().attachmentChapters(rows) {
            yield()
            rows.value = all.take(12)
            yield()
            rows.value = all
        }.toList()

        assertEquals(listOf(4, 12, 27), received.map { it.size })
    }

    @Test
    fun aCompleteListStaysLocalAndAnOfflinePartialListRemainsUsable() = runTest {
        val kept = networkChapter(1, 42)
        val rows = MutableStateFlow(listOf(kept, networkChapter(1, 43).copy(removedAt = SEED_TIME)))
        val novel = networkNovel()
        var requested = false

        val local = novel.copy(chapterListCompleteAt = SEED_TIME).attachmentChapters(rows) { requested = true }
        val offline = novel.attachmentChapters(rows) { throw IOException("offline") }

        assertEquals(listOf(kept), local.single())
        assertFalse(requested)
        assertEquals(listOf(kept), offline.single())
    }
}
