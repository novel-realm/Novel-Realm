package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.feature.reader.chapter.ReaderTestbed
import com.novelrealm.mobile.feature.reader.readtime.ReadTimer
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderProgressWriterTest {

    @get:Rule val main = MainDispatcherRule()

    @Test
    fun aClockSetDuringAReadingLeavesTheTimeReadAsItWas() = runTest(main.dispatcher) {
        val bed = ReaderTestbed.open(this, main.dispatcher)
        val novel = bed.database.novel()
        val chapter = bed.database.chapters(novel.id, 1).single()
        val timer = TestTimeSource()
        var now = Instant.parse("2026-12-22T16:00:00Z")
        val clock = object : Clock {
            override fun now(): Instant = now
        }

        val writer = ReaderProgressWriter(bed.progressRepository, this, clock, ReadTimer(timer))
        val history = HistoryRepository(bed.database.handler)

        listOf((-20).minutes, 60.minutes).forEach { change ->
            writer.restartReadTimer()
            timer += 3.minutes
            now += change
            writer.flushReadTimer(chapter.id)
        }

        assertEquals(6.minutes.inWholeMilliseconds, history.getTotalReadDuration())
        assertEquals(now, history.getHistoryByNovelId(novel.id).single().readAt)
    }
}
