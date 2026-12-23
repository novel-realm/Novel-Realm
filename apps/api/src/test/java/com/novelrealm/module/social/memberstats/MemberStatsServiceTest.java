package com.novelrealm.module.social.memberstats;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import com.novelrealm.module.social.memberstats.MemberStatsService.Library;
import com.novelrealm.module.social.memberstats.MemberStatsService.Novel;
import com.novelrealm.module.social.memberstats.MemberStatsService.Reading;
import com.novelrealm.module.social.memberstats.MemberStatsService.Scope;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsPeriod;

class MemberStatsServiceTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);
    private static final Library LIBRARY = new Library(
            Map.of(10L, new Novel("Short", null, true, false), 20L, new Novel("Long", "/long.jpg", false, true)));
    private static final List<Reading> READINGS = List.of(
            read(10L, Instant.parse("2026-12-04T22:30:00Z")),
            read(10L, Instant.parse("2026-12-05T08:00:00Z")),
            read(20L, Instant.parse("2026-03-10T12:00:00Z")),
            read(20L, Instant.parse("2025-11-02T12:00:00Z")));

    @Test
    void theYearCountsOnlyItsReadingsInTheZoneOfTheViewer() {
        var stats = MemberStatsService.compute(READINGS, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));

        assertThat(stats.year()).isEqualTo(2026);
        assertThat(stats.chaptersRead()).isEqualTo(3);
        assertThat(stats.novelsCompleted()).isEqualTo(1);
        assertThat(stats.readingDays()).isEqualTo(3);
        assertThat(stats.currentStreak()).isEqualTo(2);
        assertThat(stats.months()).hasSize(12);
        assertThat(stats.months().get(2).month()).isEqualTo("2026-03");
        assertThat(stats.months().get(11).chapters()).isEqualTo(2);
        assertThat(Objects.requireNonNull(stats.hours()).get(23)).isEqualTo(1);
        assertThat(stats.days()).hasSize(182).last().satisfies(day -> assertThat(day.chapters()).isEqualTo(1));
        assertThat(stats.topNovels()).extracting(novel -> novel.title()).containsExactly("Short", "Long");
    }

    @Test
    void theWholeHistoryShowsTheLastTwelveMonthsAndHidesTheOwnerFiguresFromOthers() {
        var stats = MemberStatsService.compute(READINGS, LIBRARY, new Scope(StatsPeriod.ALL, PARIS, TODAY, false));

        assertThat(stats.year()).isNull();
        assertThat(stats.chaptersRead()).isEqualTo(4);
        assertThat(stats.months().getFirst().month()).isEqualTo("2026-01");
        assertThat(stats.currentStreak()).isNull();
        assertThat(stats.longestStreak()).isNull();
        assertThat(stats.days()).isNull();
        assertThat(stats.hours()).isNull();
        assertThat(stats.topNovels()).extracting(novel -> novel.title()).containsExactly("Long");
        assertThat(stats.topNovels().getFirst().chapters()).isEqualTo(2);
    }

    @Test
    void theReadingTimeAddsWhatWasSpentOnTheChaptersOfThePeriodReadOrNot() {
        List<Reading> readings = List.of(new Reading(10L, Instant.parse("2026-12-05T08:00:00Z"), null, List.of(), true, 180_000),
                new Reading(20L, Instant.parse("2026-06-01T08:00:00Z"), null, List.of(), false, 120_000),
                new Reading(20L, Instant.parse("2025-06-01T08:00:00Z"), null, List.of(), true, 60_000));

        var year = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));
        var all = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.ALL, PARIS, TODAY, false));

        assertThat(year.readingTimeMs()).isEqualTo(300_000);
        assertThat(year.chaptersRead()).isEqualTo(1);
        assertThat(year.readingDays()).isEqualTo(1);
        assertThat(all.readingTimeMs()).isEqualTo(360_000);
        assertThat(all.chaptersRead()).isEqualTo(2);
    }

    @Test
    void theRunOfDaysAndTheRecordGoThroughTheNewYear() {
        LocalDate today = LocalDate.of(2027, 1, 10);
        List<Reading> readings = LocalDate.of(2026, 12, 1).datesUntil(today.plusDays(1))
                .map(day -> read(10L, day.atTime(12, 0).atZone(PARIS).toInstant())).toList();

        var stats = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, today, true));

        assertThat(stats.chaptersRead()).isEqualTo(10);
        assertThat(stats.currentStreak()).isEqualTo(41);
        assertThat(stats.longestStreak()).isEqualTo(41);
    }

    @Test
    void theRecordIsTheLongestRunOfEveryYearWhateverThePeriod() {
        List<Reading> readings = Stream.concat(
                LocalDate.of(2025, 3, 1).datesUntil(LocalDate.of(2025, 3, 8)), Stream.of(TODAY.minusDays(1), TODAY))
                .map(day -> read(10L, day.atTime(12, 0).atZone(PARIS).toInstant())).toList();

        var stats = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));

        assertThat(stats.readingDays()).isEqualTo(2);
        assertThat(stats.currentStreak()).isEqualTo(2);
        assertThat(stats.longestStreak()).isEqualTo(7);
    }

    @Test
    void theTimeOfAReadingWithoutADateCountsInNoYear() {
        List<Reading> readings = List.of(new Reading(10L, null, null, List.of(), false, 3_600_000),
                new Reading(20L, Instant.parse("2026-06-01T08:00:00Z"), null, List.of(), false, 120_000));

        var year = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));
        var all = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.ALL, PARIS, TODAY, true));

        assertThat(year.readingTimeMs()).isEqualTo(120_000);
        assertThat(all.readingTimeMs()).isEqualTo(3_720_000);
    }

    @Test
    void aChapterOfANovelTheCatalogueLacksCountsWithoutAWork() {
        List<Reading> readings = List.of(read(null, Instant.parse("2026-12-05T09:00:00Z")),
                read(10L, Instant.parse("2026-12-05T10:00:00Z")));

        var stats = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));

        assertThat(stats.chaptersRead()).isEqualTo(2);
        assertThat(stats.readingDays()).isEqualTo(1);
        assertThat(stats.topNovels()).extracting(novel -> novel.title()).containsExactly("Short");
    }

    @Test
    void aChapterReadAgainKeepsEveryDayItWasReadAndCountsOnceInEachTotal() {
        List<Reading> readings = List.of(read(20L, Instant.parse("2026-12-03T20:00:00Z")),
                finished(10L, "2025-11-02T12:00:00Z", "2026-11-30T20:00:00Z", "2026-12-04T20:00:00Z",
                        "2026-12-05T21:00:00Z"));

        var year = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));
        var all = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.ALL, PARIS, TODAY, true));

        assertThat(year.chaptersRead()).isEqualTo(2);
        assertThat(year.readingDays()).isEqualTo(4);
        assertThat(year.currentStreak()).isEqualTo(3);
        assertThat(year.longestStreak()).isEqualTo(3);
        assertThat(year.months().subList(10, 12)).extracting(month -> month.chapters()).containsExactly(1L, 2L);
        assertThat(Objects.requireNonNull(year.hours()).subList(21, 23)).containsExactly(3L, 1L);
        assertThat(Objects.requireNonNull(year.days()).subList(179, 182)).extracting(day -> day.chapters())
                .containsExactly(1L, 1L, 1L);
        assertThat(year.topNovels()).extracting(novel -> novel.chapters()).containsExactly(1L, 1L);
        assertThat(all.chaptersRead()).isEqualTo(2);
        assertThat(all.readingDays()).isEqualTo(5);
    }

    @Test
    void aChapterMarkedReadAndOpenedOnALaterDayCountsOnBothAndOneOpenedTheSameDayOnce() {
        List<Reading> readings = List.of(marked("2026-12-04T20:00:00Z", "2026-12-05T21:00:00Z"),
                marked("2026-12-03T08:00:00Z", "2026-12-03T09:00:00Z"),
                marked("2026-12-05T08:00:00Z", "2026-12-02T09:00:00Z"));

        var stats = MemberStatsService.compute(readings, LIBRARY, new Scope(StatsPeriod.YEAR, PARIS, TODAY, true));

        assertThat(stats.chaptersRead()).isEqualTo(3);
        assertThat(stats.currentStreak()).isEqualTo(4);
        assertThat(Objects.requireNonNull(stats.days()).subList(178, 182)).extracting(day -> day.chapters())
                .containsExactly(1L, 1L, 1L, 1L);
    }

    private static Reading read(@Nullable Long novelId, Instant time) {
        return new Reading(novelId, time, null, List.of(), true, 0);
    }

    /** A chapter finished at each of these times, the last one its last reading. */
    private static Reading finished(long novelId, String... times) {
        List<Instant> finishes = Stream.of(times).map(Instant::parse).toList();

        return new Reading(novelId, finishes.getLast(), null, finishes, true, 0);
    }

    /** A chapter marked read at one time and last opened at another, never finished. */
    private static Reading marked(String at, String opened) {
        return new Reading(10L, Instant.parse(opened), Instant.parse(at), List.of(), true, 0);
    }
}
