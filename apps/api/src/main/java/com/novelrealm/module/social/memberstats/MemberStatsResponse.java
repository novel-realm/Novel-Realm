package com.novelrealm.module.social.memberstats;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;

/**
 * The reading of a member over a period, for the stats of their profile. The days, the streaks, the calendar and the
 * hours count every finish of a chapter, so that one read again keeps the day it was read before. A chapter counts once
 * in each total: the period, each month and each novel. The streaks, the calendar and the hours are the member's own:
 * they are null for everyone else. The streaks and the calendar span the years, whatever the period.
 *
 * @param readingTimeMs the time the member's devices spent reading the chapters dated in the period, in milliseconds
 */
public record MemberStatsResponse(
        StatsPeriod period,
        @Nullable Integer year,
        long chaptersRead,
        long novelsCompleted,
        long readingDays,
        long readingTimeMs,
        @Nullable Long currentStreak,
        @Nullable Long longestStreak,
        List<StatsMonthResponse> months,
        @Nullable List<StatsDayResponse> days,
        @Nullable List<Long> hours,
        List<StatsNovelResponse> topNovels
) {

    MemberStatsResponse located(LocatorProjection locators) {
        return new MemberStatsResponse(period, year, chaptersRead, novelsCompleted, readingDays, readingTimeMs,
                currentStreak, longestStreak, months, days, hours,
                topNovels.stream().map(novel -> novel.located(locators)).toList());
    }

    public enum StatsPeriod { YEAR, ALL }

    /** {@code month} is the year and month, {@code 2026-03}. */
    public record StatsMonthResponse(String month, long chapters) {}

    /** {@code chapters} counts the finishes of the day. */
    public record StatsDayResponse(LocalDate date, long chapters) {}

    /** {@code novelRef} locates the default edition of the novel at its source. */
    public record StatsNovelResponse(long novelId, String title, @Nullable String coverImageUrl, long chapters,
            @Nullable NovelRefResponse novelRef) {

        StatsNovelResponse located(LocatorProjection locators) {
            return new StatsNovelResponse(novelId, title, coverImageUrl, chapters, locators.novel(novelId));
        }
    }
}
