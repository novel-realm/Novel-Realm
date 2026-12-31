package com.novelrealm.mobile.core.ui.date

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY

internal val longDateFormatter: DateTimeFormatter
    get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)

internal fun parseInstant(iso: String?): Instant? {
    if (iso.isNullOrBlank()) return null

    return runCatching { Instant.parse(iso) }
        .getOrElse { runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull() }
}

@Composable
fun relativeDayLabel(iso: String?): UiText = relativeDayLabel(iso, rememberLocalDay())

internal fun relativeDayLabel(iso: String?, day: LocalDay): UiText =
    parseInstant(iso)?.let { relativeDayLabel(it, day) } ?: UiText.Resource(R.string.ui_date_earlier_label)

internal fun relativeDayLabel(instant: Instant, day: LocalDay): UiText {
    val date = instant.atZone(day.zone).toLocalDate()
    val today = day.date

    return when (date) {
        today -> UiText.Resource(R.string.ui_date_today_label)
        today.minusDays(1) -> UiText.Resource(R.string.ui_date_yesterday_label)
        else -> UiText.Raw(date.format(day.formatter))
    }
}

internal fun compactDateLabel(iso: String?, day: LocalDay): String {
    val local = parseInstant(iso)?.atZone(day.zone) ?: return ""

    return local.format(if (local.toLocalDate() == day.date) day.patterns.time else day.patterns.day)
}

fun timeLabel(iso: String?, zone: ZoneId = ZoneId.systemDefault(),
    formatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)): String =
    parseInstant(iso)?.atZone(zone)?.toLocalTime()?.format(formatter).orEmpty()

internal fun calendarDay(iso: String?, zone: ZoneId) = parseInstant(iso)?.atZone(zone)?.toLocalDate()

fun dateLabel(iso: String?, zone: ZoneId = ZoneId.systemDefault(),
    formatter: DateTimeFormatter = longDateFormatter): String =
    calendarDay(iso, zone)?.format(formatter).orEmpty()

/**
 * A local clock ahead of the server's gives a negative age: it reads as "just now" rather than "-3 min ago".
 */
fun relativeTimeLabel(iso: String?, clock: Clock = Clock.systemDefaultZone(),
    formatter: DateTimeFormatter = longDateFormatter): UiText {
    val instant = parseInstant(iso) ?: return UiText.Raw("")

    val minutes = Duration.between(instant, clock.instant()).toMinutes()

    return when {
        minutes < 1 -> UiText.Resource(R.string.ui_date_just_now_label)
        minutes < MINUTES_PER_HOUR -> UiText.Plural(R.plurals.ui_date_relative_minute_count, (minutes).toInt())
        minutes < MINUTES_PER_DAY -> UiText.Plural(R.plurals.ui_date_relative_hour_count,
            (minutes / MINUTES_PER_HOUR).toInt())
        minutes < MINUTES_PER_WEEK -> UiText.Plural(R.plurals.ui_date_relative_day_count,
            (minutes / MINUTES_PER_DAY).toInt())
        else -> UiText.Raw(dateLabel(iso, clock.zone, formatter))
    }
}
