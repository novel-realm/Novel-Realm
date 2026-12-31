package com.novelrealm.mobile.core.ui.date

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal val frenchPatterns = DatePatterns(Locale.FRANCE, frenchPattern("HH:mm"), frenchPattern("d MMM"),
    frenchPattern("d MMM yyyy"))

internal fun frenchPattern(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.FRANCE)

private val NOW: Instant = Instant.parse("2026-03-12T15:00:00Z")
private val CLOCK: Clock = Clock.fixed(NOW, ZoneOffset.UTC)

class DateFormatterTest {

    @Test
    fun theSystemExamplePrecedesBothNumericOrdersIsoAndBothMonthNameOrders() {
        val system = frenchPattern("dd/MM/yyyy")
        val date = java.time.LocalDate.of(2026, 12, 3)

        assertEquals(listOf("03/12/2026", "12/03/26", "03/12/26", "2026-12-03", "03 déc. 2026", "déc. 03, 2026"),
            CalendarDateFormat.entries.map { date.format(it.formatter(system)) })
    }

    @Test
    fun compactAndGroupedLabelsAdvanceTogetherAcrossMidnightAndZoneChanges() {
        val instant = Instant.parse("2026-01-31T22:59:59Z")
        val stamp = "2026-01-31T23:58:00+01:00"
        val zone = ZoneOffset.ofHours(1)
        val before = LocalDay.from(Clock.fixed(instant, zone)).copy(patterns = frenchPatterns)
        val after = LocalDay.from(Clock.fixed(instant.plusSeconds(1), zone)).copy(patterns = frenchPatterns)
        val utc = LocalDay.from(Clock.fixed(instant.plusSeconds(1), ZoneOffset.UTC)).copy(patterns = frenchPatterns)

        assertEquals("23:58", compactDateLabel(stamp, before))
        assertEquals(UiText.Resource(R.string.ui_date_today_label), relativeDayLabel(stamp, before))
        assertEquals("31 janv.", compactDateLabel(stamp, after))
        assertEquals(UiText.Resource(R.string.ui_date_yesterday_label), relativeDayLabel(stamp, after))
        assertEquals("22:58", compactDateLabel(stamp, utc))
        assertEquals(UiText.Resource(R.string.ui_date_today_label), relativeDayLabel(stamp, utc))
        assertEquals("", compactDateLabel("invalid", utc))
        assertEquals(UiText.Resource(R.string.ui_date_earlier_label), relativeDayLabel("invalid", utc))
    }

    @Test
    fun dayFirstDatesDistinguishTheSameDayInDifferentYears() {
        val format = CalendarDateFormat.DAY_FIRST.formatter(longDateFormatter)
        val stamp = "2025-03-01T10:00:00Z"
        val later = "2026-03-01T10:00:00Z"

        assertEquals(UiText.Raw("01/03/25"), relativeTimeLabel(stamp, CLOCK, format))
        assertEquals("01/03/26", dateLabel(later, CLOCK.zone, format))
        org.junit.Assert.assertNotEquals(calendarDay(stamp, CLOCK.zone), calendarDay(later, CLOCK.zone))
    }

    @Test
    fun parseInstantReadsUtcAndOffsetTimestamps() {
        assertEquals(NOW, parseInstant("2026-03-12T15:00:00Z"))
        assertEquals(NOW, parseInstant("2026-03-12T17:00:00+02:00"))
    }

    @Test
    fun parseInstantReturnsNullForBlankOrMalformedText() {
        assertNull(parseInstant(null))
        assertNull(parseInstant(" "))
        assertNull(parseInstant("12 mars"))
    }

    @Test
    fun relativeDayLabelNamesTodayYesterdayThenTheFullDate() {
        val day = LocalDay.from(CLOCK)

        assertEquals(UiText.Resource(R.string.ui_date_today_label), relativeDayLabel("2026-03-12T01:00:00Z", day))
        assertEquals(UiText.Resource(R.string.ui_date_yesterday_label), relativeDayLabel("2026-03-11T23:00:00Z", day))
        assertEquals(UiText.Raw("9 mars 2026"),
            relativeDayLabel("2026-03-09T10:00:00Z",
                LocalDay.from(CLOCK).copy(formatter = frenchPattern("d MMMM yyyy"))))
    }

    @Test
    fun relativeDayLabelGroupsAnUnreadableDateWithTheOlderOnes() {
        assertEquals(UiText.Resource(R.string.ui_date_earlier_label), relativeDayLabel(null, LocalDay.from(CLOCK)))
    }

    @Test
    fun timeAndDateLabelsFormatInTheGivenZoneAndStayEmptyWithoutDate() {
        assertEquals("15:00", timeLabel("2026-03-12T15:00:00Z", ZoneOffset.UTC, frenchPatterns.time))
        assertEquals("12 mars 2026", dateLabel("2026-03-12T15:00:00Z", ZoneOffset.UTC, frenchPattern("d MMMM yyyy")))
        assertEquals("", timeLabel(null, ZoneOffset.UTC))
        assertEquals("", dateLabel("", ZoneOffset.UTC))

        val english = DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.US)

        assertEquals("March 12, 2026", dateLabel("2026-03-12T15:00:00Z", ZoneOffset.UTC, english))
    }

    @Test
    fun relativeTimeLabelCountsMinutesHoursThenDays() {
        assertEquals(UiText.Plural(R.plurals.ui_date_relative_minute_count, 12),
            relativeTimeLabel("2026-03-12T14:48:00Z", CLOCK))
        assertEquals(UiText.Plural(R.plurals.ui_date_relative_hour_count, 3),
            relativeTimeLabel("2026-03-12T11:30:00Z", CLOCK))
        assertEquals(UiText.Plural(R.plurals.ui_date_relative_day_count, 4),
            relativeTimeLabel("2026-03-08T15:00:00Z", CLOCK))
    }

    @Test
    fun relativeTimeLabelShowsTheDateBeyondAWeek() {
        assertEquals(UiText.Raw("1 mars 2026"),
            relativeTimeLabel("2026-03-01T15:00:00Z", CLOCK, frenchPattern("d MMMM yyyy")))
    }

    @Test
    fun relativeTimeLabelReadsAFutureTimestampAsJustNow() {
        assertEquals(UiText.Resource(R.string.ui_date_just_now_label), relativeTimeLabel("2026-03-12T15:03:00Z", CLOCK))
        assertEquals(UiText.Resource(R.string.ui_date_just_now_label), relativeTimeLabel("2026-03-12T15:00:00Z", CLOCK))
    }
}
