package com.novelrealm.mobile.feature.profile.stats

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.novelrealm.client.model.MemberStatsResponse
import com.novelrealm.client.model.StatsDayResponse
import com.novelrealm.client.model.StatsMonthResponse
import com.novelrealm.client.model.StatsPeriod
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.profile.pager.ProfileTabEdges
import com.novelrealm.mobile.testing.SCREENSHOT_DEVICE
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.testing.ScreenshotRule
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MONTHS = 12
private const val CALENDAR_DAYS = 182L
private const val NOON = 12
private const val HOURS_LABELLED = 4

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], qualifiers = SCREENSHOT_DEVICE, application = ScreenshotApplication::class)
class ProfileStatsTabTest {
    @get:Rule val screen = ScreenshotRule()

    @Test
    fun onNewYearsDayTheRunOfDaysAndTheCalendarStayAndOnlyTheYearIsEmpty() {
        show(statsOf(chapters = 0, streak = 41))

        listOf(R.string.profile_stats_current_streak, R.string.profile_stats_empty_period,
            R.string.profile_stats_calendar).forEach(::assertShown)
    }

    @Test
    fun theTimeSpentOnAChapterNotFinishedShows() {
        show(statsOf(chapters = 0, readingTimeMs = 120_000))

        assertShown(R.string.profile_stats_time_spent)
    }

    @Test
    @Config(qualifiers = "fr-rFR-w360dp-h800dp-port-xxhdpi")
    fun hundredsOfHoursFitOnOneLineBesideTheDaysRead() {
        checkOverview(1f)
    }

    @Test
    @Config(qualifiers = "fr-rFR-w360dp-h800dp-port-xxhdpi")
    fun theMinutesAndCaptionStayVisibleAtDoubleFontSize() {
        checkOverview(2f)
    }

    private fun checkOverview(fontScale: Float) {
        screen.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                StatsSection(text(R.string.profile_stats_overview_title)) {
                    StatsOverview(statsOf(chapters = 42, readingTimeMs = (353 * 60 + 29) * 60_000L))
                }
            }
        }

        val labels = listOf(R.string.profile_stats_chapters_read, R.string.profile_stats_novels_completed,
            R.string.profile_stats_reading_days, R.string.profile_stats_time_spent,
            R.string.profile_stats_current_streak, R.string.profile_stats_record)
        val heights = labels.map { screen.compose.onNodeWithText(text(it)).fetchSemanticsNode().size.height }
        val value = layout("353 h 29 min")
        val caption = layout(text(R.string.profile_stats_time_spent))

        assertEquals(1, heights.distinct().size)
        assertEquals(1, value.lineCount)
        assertFalse(value.hasVisualOverflow)
        assertEquals(caption.layoutInput.text.length, caption.getLineEnd(caption.lineCount - 1))
        assertTrue(caption.getLineBottom(caption.lineCount - 1) <= caption.size.height)
    }

    private fun layout(value: String): TextLayoutResult {
        val node = screen.compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)

        return layouts.single()
    }

    @Test
    fun aMemberWhoReadNothingSeesTheEmptyTab() {
        show(statsOf(chapters = 0))

        screen.compose.onNodeWithText(text(R.string.profile_stats_empty_period)).assertIsDisplayed()
        screen.compose.onNodeWithText(text(R.string.profile_stats_overview_title)).assertDoesNotExist()
    }

    @Test
    fun theHoursUnderTheReadingMomentAreWhole() {
        val hours = List(24) { if (it == NOON) 1L else 0L }
        show(statsOf(chapters = 1).copy(hours = hours))
        assertShown(R.string.profile_stats_reading_moment)

        val labels = screen.compose.onAllNodes(hasText(":00", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().map { node ->
                mutableListOf<TextLayoutResult>().also { found ->
                    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found)
                }.single()
            }

        assertEquals(HOURS_LABELLED, labels.size)
        assertTrue(labels.all { it.size.width >= it.multiParagraph.maxIntrinsicWidth.toInt() })
    }

    @Test
    fun theNoticeOfATabClosedToTheMembersLeadsToItsSettingAndScrollsWithTheRows() {
        var shown = 0
        show(statsOf(chapters = 1), ProfileTabEdges(onShow = { shown++ }))

        screen.compose.onNode(hasText(text(R.string.profile_only_you_notice)) and hasAnyAncestor(hasScrollAction()))
            .assertIsDisplayed()
        screen.compose.onNodeWithText(text(R.string.profile_show_tab_label)).performClick()

        screen.compose.runOnIdle { assertEquals(1, shown) }
    }

    private fun show(stats: MemberStatsResponse, edges: ProfileTabEdges = ProfileTabEdges()) {
        val state = ProfileStatsUiState(owner = true, loaded = mapOf(StatsPeriod.YEAR to stats), loading = false)

        screen.show { ProfileStatsTab(state, {}, edges) }
    }

    private fun assertShown(label: Int) {
        screen.compose.onNode(hasScrollAction()).performScrollToNode(hasText(text(label)))
        screen.compose.onNodeWithText(text(label)).assertIsDisplayed()
    }

    private fun text(label: Int) = screen.compose.activity.getString(label)
}

/** The stats of an owner with [chapters] read in the period, and a run of [streak] days that reached the calendar. */
internal fun statsOf(chapters: Long, streak: Long = 0, readingTimeMs: Long = 0,
    period: StatsPeriod = StatsPeriod.YEAR): MemberStatsResponse {
    val today = LocalDate.of(2027, 1, 1)
    val days = (0 until CALENDAR_DAYS).map { day ->
        StatsDayResponse(if (day in 1..streak) 1 else 0, today.minusDays(day).toString())
    }.reversed()

    return MemberStatsResponse(chaptersRead = chapters, currentStreak = streak, days = days, hours = List(24) { 0L },
        longestStreak = streak, months = (1..MONTHS).map { StatsMonthResponse(0, "${YearMonth.of(today.year, it)}") },
        novelsCompleted = 0, period = period, readingDays = 0, readingTimeMs = readingTimeMs,
        topNovels = emptyList(), year = today.year)
}
