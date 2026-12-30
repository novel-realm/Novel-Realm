package com.novelrealm.mobile.feature.profile.stats

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.MemberStatsResponse
import com.novelrealm.client.model.StatsNovelResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.chart.NrBarChart
import com.novelrealm.mobile.core.designsystem.chart.NrHeatmap
import com.novelrealm.mobile.core.designsystem.chart.NrStat
import com.novelrealm.mobile.core.designsystem.chart.NrStatFigure
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

private val CoverWidth = NrSocialGeometry.cover
private const val MILLIS_PER_HOUR = 60 * 60 * 1000L
private const val HOURS_LABELLED_EVERY = 6

/** A titled block of the stats, with the gutters of the page. */
@Composable
internal fun StatsSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.md),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NrText(NrTextRole.Section, title, Modifier.semantics { heading() })
        content()
    }
}

/** The figures of the period; the owner also sees the run of days they are on and their longest, over the years. */
@Composable
internal fun StatsOverview(stats: MemberStatsResponse) {
    val figures = listOfNotNull(
        NrStat(stats.chaptersRead.toString(), stringResource(R.string.profile_stats_chapters_read)),
        NrStat(stats.novelsCompleted.toString(), stringResource(R.string.profile_stats_novels_completed)),
        NrStat(stats.readingDays.toString(), stringResource(R.string.profile_stats_reading_days)),
        NrStat(timeSpent(stats.readingTimeMs), stringResource(R.string.profile_stats_time_spent)),
        stats.currentStreak?.let {
            val count = pluralStringResource(R.plurals.profile_stats_day_count, it.toInt(), it)
            val label = stringResource(R.string.profile_stats_current_streak)
            NrStat(count, label, Icons.Outlined.LocalFireDepartment, MaterialTheme.colorScheme.tertiary)
        },
        stats.longestStreak?.let {
            val count = pluralStringResource(R.plurals.profile_stats_day_count, it.toInt(), it)
            NrStat(count, stringResource(R.string.profile_stats_record), Icons.Outlined.EmojiEvents)
        },
    )

    Column(Modifier.height(IntrinsicSize.Min), verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        figures.chunked(2).forEach { pair ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
                pair.forEach { FigureTile(it, Modifier.weight(1f).fillMaxHeight()) }

                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FigureTile(stat: NrStat, modifier: Modifier = Modifier) {
    NrSurface(NrSurfaceSpec(NrSurfaceRole.Subtle, NrShape.medium), modifier) {
        NrStatFigure(stat, Modifier.padding(horizontal = NrSpace.md, vertical = NrSpace.xs))
    }
}

@Composable
internal fun StatsMonths(stats: MemberStatsResponse) {
    val locale = LocalConfiguration.current.locales[0]
    val bars = monthBars(stats, locale).map { bar ->
        val (month, year, chapters) = bar.description.split('|')
        val count = chapters.toInt()
        bar.copy(description = stringResource(R.string.profile_stats_month_bar_description, month, year.toInt(),
            pluralStringResource(R.plurals.profile_stats_chapter_count, count, count)))
    }

    val best = bestMonth(stats, locale)
    val summary = if (best == null) stringResource(R.string.profile_stats_no_reading) else stringResource(
        R.string.profile_stats_best_month_description, best.first,
        pluralStringResource(R.plurals.profile_stats_chapter_count, best.second.toInt(), best.second))
    StatsSection(stringResource(R.string.profile_stats_each_month)) {
        if (stats.chaptersRead == 0L) NrText(NrTextRole.Meta, stringResource(R.string.profile_stats_empty_period))
        else NrBarChart(bars, summary)
    }
}

/** The last six months day by day; only the owner sees it. */
@Composable
internal fun StatsCalendar(stats: MemberStatsResponse) {
    val days = stats.days ?: return
    val active = days.count { it.chapters > 0 }

    val activeLabel = pluralStringResource(R.plurals.profile_stats_day_count, active, active)
    val description = pluralStringResource(R.plurals.profile_stats_calendar_description,
        days.size, activeLabel, days.size)
    StatsSection(stringResource(R.string.profile_stats_calendar)) {
        NrHeatmap(calendar(days), description)
    }
}

@Composable
private fun timeSpent(milliseconds: Long): String {
    val (hours, minutes) = readingTime(milliseconds)

    return if (hours > 0) stringResource(R.string.profile_stats_time_hours, hours, minutes)
    else stringResource(R.string.profile_stats_time_minutes, minutes)
}

@Composable
internal fun StatsNovels(stats: MemberStatsResponse, onNovel: (CommunityNovel) -> Unit) {
    if (stats.topNovels.isEmpty()) return

    StatsSection(stringResource(R.string.profile_stats_top_novels)) {
        stats.topNovels.forEachIndexed { rank, novel ->
            TopNovel(rank + 1, novel) { onNovel(CommunityNovel(novel.novelId, novel.novelRef)) }
        }
    }
}

@Composable
private fun TopNovel(rank: Int, novel: StatsNovelResponse, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = NrSize.touch).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        NrText(NrTextRole.Section, "$rank", options = NrTextOptions(color = MaterialTheme.colorScheme.primary))
        NovelCover(novel.coverImageUrl, null, Modifier.width(CoverWidth),
            CoverFrame(shape = NrShape.tiny, fallbackTitle = novel.title))
        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, novel.title,
                options = NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
            NrText(NrTextRole.Meta, pluralStringResource(R.plurals.profile_stats_chapter_count,
                novel.chapters.toInt(), novel.chapters))
        }
    }
}

/** The hours the owner reads at, and the part of the day they read the most in. */
@Composable
internal fun StatsMoment(stats: MemberStatsResponse) {
    val hours = stats.hours ?: return
    val moment = readingMoment(hours) ?: return

    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val timeFormat = remember(locale, is24Hour) {
        val skeleton = if (is24Hour) "Hm" else "hm"
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    val verdict = stringResource(moment.verdict)
    val bars = hourBars(hours).map { bar ->
        val (hour, chapters) = bar.description.split('|').map(String::toInt)
        val time = timeFormat.format(Date(hour * MILLIS_PER_HOUR))
        bar.copy(label = if (hour % HOURS_LABELLED_EVERY == 0) time else "",
            description = stringResource(R.string.profile_stats_hour_bar_description, time,
                pluralStringResource(R.plurals.profile_stats_chapter_count, chapters, chapters)))
    }

    StatsSection(stringResource(R.string.profile_stats_reading_moment)) {
        NrText(NrTextRole.Body, verdict)
        NrBarChart(bars, stringResource(R.string.profile_stats_hour_chart_description, verdict.lowercase(locale)))
    }
}
