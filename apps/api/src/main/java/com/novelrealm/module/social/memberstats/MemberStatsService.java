package com.novelrealm.module.social.memberstats;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.access.SocialAccessService.OptInTab;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsDayResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsMonthResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsNovelResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsPeriod;

/**
 * The stats of a member over a period, from the chapters their devices synced as read or spent time on and the novels
 * these belong to, dated in the zone of the viewer. A chapter read counts on the day of each of its finishes; one the
 * reader never finished counts by {@code member_read_at}: its last reading, else, once the history was cleared, the
 * position it reached, else the time it was marked read; opened after the day it was marked read, it counts on both. The
 * reading time adds what every device spent on the chapters whose last reading falls in the period; that of a chapter
 * nothing dates counts in the whole history alone.
 * A novel the catalogue does not hold yet counts its chapters, but no work or completion.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class MemberStatsService {

    private static final int TOP_NOVELS = 3;
    private static final int CALENDAR_DAYS = 182;
    private static final int MONTHS = 12;
    private static final int HOURS = 24;

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final LocatorService locators;

    MemberStatsService(JdbcClient jdbc, SocialAccessService access, LocatorService locators) {
        this.jdbc = jdbc;
        this.access = access;
        this.locators = locators;
    }

    MemberStatsResponse stats(String email, MemberStatsRequest request) {
        long viewer = access.profileViewer(email, request.member(), request.preview(), OptInTab.STATS);
        var zone = request.zone();
        var scope = new Scope(request.period(), zone, LocalDate.now(zone), viewer == request.member());

        MemberStatsResponse stats = compute(readings(request.member()), library(request.member()), scope);

        return stats.located(locators.locate(stats.topNovels(), StatsNovelResponse::novelId));
    }

    private List<Reading> readings(long member) {
        return jdbc.sql("""
                SELECT e.novel_id, mc.read, mc.read_duration_ms, member_read_at(mc) AS read_time,
                    CASE WHEN mc.read THEN NULLIF(mc.read_changed_at, 0) END AS marked_at,
                    ARRAY(SELECT CAST(EXTRACT(EPOCH FROM finish.finished_at) * 1000 AS bigint)
                          FROM member_chapter_finish finish WHERE finish.member_chapter_id = mc.id) AS finishes
                FROM member_chapter mc JOIN member_novel mn ON mn.id = mc.member_novel_id
                LEFT JOIN novel_editions e ON e.id = mn.edition_id
                WHERE mc.user_id = :member AND (mc.read OR mc.read_duration_ms > 0)
                """).param("member", member)
                .query((row, index) -> {
                    OffsetDateTime time = row.getObject("read_time", OffsetDateTime.class);
                    Long marked = row.getObject("marked_at", Long.class);
                    List<Instant> finishes = Stream.of((Long[]) row.getArray("finishes").getArray())
                            .map(Instant::ofEpochMilli).toList();

                    return new Reading(row.getObject("novel_id", Long.class), time == null ? null : time.toInstant(),
                            marked == null ? null : Instant.ofEpochMilli(marked), finishes, row.getBoolean("read"),
                            row.getLong("read_duration_ms"));
                }).list();
    }

    private Library library(long member) {
        // A work merged from two sources holds an edition of each: it is finished once an edition the member reads it
        // in is read to its last chapter the catalogue holds.
        Map<Long, Novel> novels = jdbc.sql("""
                SELECT n.id, n.title, n.cover_image_url, bool_or(edition.total > 0 AND edition.read = edition.total) AS finished,
                    n.id IN (SELECT novel_id FROM social_shown_novels WHERE user_id = :member) AS shown
                FROM member_novel mn
                JOIN novel_editions e ON e.id = mn.edition_id JOIN novels n ON n.id = e.novel_id
                CROSS JOIN LATERAL (SELECT (SELECT count(*) FROM chapters c WHERE c.edition_id = e.id) AS total,
                    (SELECT count(*) FROM member_chapter mc JOIN chapters c ON c.id = mc.chapter_id AND c.edition_id = e.id
                     WHERE mc.member_novel_id = mn.id AND mc.read) AS read) edition
                WHERE mn.user_id = :member
                  AND EXISTS (SELECT 1 FROM member_chapter mc WHERE mc.member_novel_id = mn.id AND mc.read)
                GROUP BY n.id, n.title, n.cover_image_url
                """).param("member", member)
                .query((row, index) -> Map.entry(row.getLong("id"),
                        new Novel(row.getString("title"), row.getString("cover_image_url"),
                                row.getBoolean("finished"), row.getBoolean("shown"))))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        return new Library(novels);
    }

    /** The stats of the period of {@code scope}, from every reading of the member. */
    static MemberStatsResponse compute(List<Reading> readings, Library library, Scope scope) {
        List<Read> all = readings.stream().filter(Reading::read)
                .map(reading -> new Read(reading.novelId(), reading.timesIn(scope.zone())))
                .filter(read -> !read.times().isEmpty()).toList();
        List<Read> period = all.stream().map(read -> read.within(scope)).filter(read -> !read.times().isEmpty())
                .toList();
        Set<LocalDate> days = daysOf(all);
        long readingTime = readings.stream().filter(reading -> scope.covers(reading.timeIn(scope.zone())))
                .mapToLong(Reading::durationMs).sum();
        boolean owner = scope.owner();

        return new MemberStatsResponse(scope.period(), scope.period() == StatsPeriod.YEAR ? scope.today().getYear() : null,
                period.size(), completed(all, library, scope), daysOf(period).size(), readingTime,
                owner ? currentStreak(days, scope.today()) : null, owner ? longestStreak(days) : null,
                months(all, scope), owner ? calendar(all, scope.today()) : null, owner ? hours(period) : null,
                topNovels(period, library, owner));
    }

    /** The novels whose every chapter is read, the last of them within the period. */
    private static long completed(List<Read> all, Library library, Scope scope) {
        Map<Long, List<Read>> byNovel = all.stream().filter(read -> read.novelId() != null)
                .collect(Collectors.groupingBy(read -> Objects.requireNonNull(read.novelId())));

        return byNovel.entrySet().stream().filter(entry -> {
            Novel novel = library.novels().get(entry.getKey());
            LocalDateTime last = timesOf(entry.getValue()).max(Comparator.naturalOrder()).orElseThrow();

            return novel != null && novel.finished() && scope.covers(last);
        }).count();
    }

    /** The days of {@code reads}, sorted. */
    private static Set<LocalDate> daysOf(List<Read> reads) {
        return timesOf(reads).map(LocalDateTime::toLocalDate).collect(Collectors.toCollection(TreeSet::new));
    }

    /** Every reading of {@code reads}, a chapter once per finish. */
    private static Stream<LocalDateTime> timesOf(List<Read> reads) {
        return reads.stream().flatMap(read -> read.times().stream());
    }

    /** The consecutive reading days up to today; a run that reached yesterday still runs. */
    private static long currentStreak(Set<LocalDate> days, LocalDate today) {
        LocalDate day = days.contains(today) ? today : today.minusDays(1);
        long streak = 0;

        while (days.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }

        return streak;
    }

    private static long longestStreak(Set<LocalDate> sortedDays) {
        long longest = 0;
        long current = 0;
        LocalDate previous = null;

        for (LocalDate day : sortedDays) {
            current = previous != null && previous.plusDays(1).equals(day) ? current + 1 : 1;
            longest = Math.max(longest, current);
            previous = day;
        }

        return longest;
    }

    /** The twelve months of the year, or the last twelve for the whole history. */
    private static List<StatsMonthResponse> months(List<Read> all, Scope scope) {
        Map<YearMonth, Long> counts = all.stream()
                .flatMap(read -> read.times().stream().map(YearMonth::from).distinct())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        YearMonth first = scope.period() == StatsPeriod.YEAR ? YearMonth.of(scope.today().getYear(), 1)
                : YearMonth.from(scope.today()).minusMonths(MONTHS - 1L);

        return IntStream.range(0, MONTHS).mapToObj(first::plusMonths)
                .map(month -> new StatsMonthResponse(month.toString(), counts.getOrDefault(month, 0L))).toList();
    }

    private static List<StatsDayResponse> calendar(List<Read> all, LocalDate today) {
        Map<LocalDate, Long> counts = timesOf(all).collect(Collectors.groupingBy(LocalDateTime::toLocalDate,
                Collectors.counting()));
        LocalDate first = today.minusDays(CALENDAR_DAYS - 1L);

        return LongStream.range(0, CALENDAR_DAYS).mapToObj(first::plusDays)
                .map(day -> new StatsDayResponse(day, counts.getOrDefault(day, 0L))).toList();
    }

    private static List<Long> hours(List<Read> period) {
        long[] counts = new long[HOURS];
        timesOf(period).forEach(time -> counts[time.getHour()]++);

        return LongStream.of(counts).boxed().toList();
    }

    /** A visitor sees the most read among the novels the member shows elsewhere, and none of the others. */
    private static List<StatsNovelResponse> topNovels(List<Read> period, Library library, boolean owner) {
        Map<Long, Long> counts = period.stream().filter(read -> read.novelId() != null)
                .collect(Collectors.groupingBy(read -> Objects.requireNonNull(read.novelId()), Collectors.counting()));

        return counts.entrySet().stream()
                .filter(entry -> {
                    Novel novel = library.novels().get(entry.getKey());

                    return novel != null && (owner || novel.shown());
                })
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .limit(TOP_NOVELS)
                .map(entry -> {
                    Novel novel = Objects.requireNonNull(library.novels().get(entry.getKey()));

                    return new StatsNovelResponse(entry.getKey(), novel.title(), novel.coverUrl(), entry.getValue(), null);
                }).toList();
    }

    /**
     * A chapter read, or unread with time spent on it, of the work the catalogue holds its novel in, none while it
     * holds it nowhere, with the time every device spent reading it; {@code time} dates its last reading, null for one
     * no reading dates, and {@code finishes} tells each time the reader finished it.
     */
    record Reading(@Nullable Long novelId, @Nullable Instant time, @Nullable Instant marked, List<Instant> finishes,
            boolean read, long durationMs) {

        @Nullable LocalDateTime timeIn(ZoneId zone) {
            return time == null ? null : LocalDateTime.ofInstant(time, zone);
        }

        /**
         * The times this chapter counts at: its finishes, or when the reader never finished it, its last reading and,
         * on an earlier day, the time it was marked read, which opening it must not take away.
         */
        List<LocalDateTime> timesIn(ZoneId zone) {
            LocalDateTime last = timeIn(zone);

            if (last == null || !finishes.isEmpty()) {
                return finishes.stream().map(at -> LocalDateTime.ofInstant(at, zone)).toList();
            }

            return Stream.concat(Stream.ofNullable(marked).map(at -> LocalDateTime.ofInstant(at, zone))
                    .filter(at -> at.toLocalDate().isBefore(last.toLocalDate())), Stream.of(last)).toList();
        }
    }

    /**
     * A novel read, {@code finished} once every chapter of the edition the member reads it in is read, {@code shown}
     * when the member names it elsewhere: a shared shelf, a favourite, a review, a comment or a post.
     */
    record Novel(String title, @Nullable String coverUrl, boolean finished, boolean shown) {}

    /** What the readings refer to: the novels read, and whether each is finished. */
    record Library(Map<Long, Novel> novels) {}

    record Scope(StatsPeriod period, ZoneId zone, LocalDate today, boolean owner) {

        boolean covers(@Nullable LocalDateTime time) {
            return period == StatsPeriod.ALL || (time != null && time.getYear() == today.getYear());
        }
    }

    /** A chapter read, at each time it counts at. */
    private record Read(@Nullable Long novelId, List<LocalDateTime> times) {

        Read within(Scope scope) {
            return new Read(novelId, times.stream().filter(scope::covers).toList());
        }
    }
}
