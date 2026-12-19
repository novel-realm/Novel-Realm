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
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsDayResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsMonthResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsNovelResponse;
import com.novelrealm.module.social.memberstats.MemberStatsResponse.StatsPeriod;

/**
 * The stats of a member over a period, from the chapters their devices synced as read or spent time on and the novels
 * these belong to, each dated in the zone of the viewer. A chapter is dated by its last finished reading, else by its
 * last reading, else by the time it was marked read, or, unread, by the time its reading was last stamped. The reading
 * time adds what every device spent on the chapters dated in the period. A novel the catalogue does not hold yet counts
 * its chapters, but no work or completion.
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
        long viewer = viewer(email, request);
        var zone = request.zone();
        var scope = new Scope(request.period(), zone, LocalDate.now(zone), viewer == request.member());

        MemberStatsResponse stats = compute(readings(request.member()), library(request.member()), scope);

        return stats.located(locators.locate(stats.topNovels(), StatsNovelResponse::novelId));
    }

    /** Who reads: the caller, or nobody in particular for the preview of one's own profile as members see it. */
    private long viewer(String email, MemberStatsRequest request) {
        long caller = access.viewer(email);
        long member = request.member();

        if (request.preview() && caller != member) {
            throw SocialAccessService.unavailable();
        }

        long viewer = request.preview() ? 0 : caller;
        boolean shown = viewer == member || jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM users u JOIN social_preference p ON p.user_id = u.id
                    WHERE u.id = :member AND u.deleted_at IS NULL AND p.show_stats AND social_can_visit(:viewer, u.id))
                """).param("member", member).param("viewer", viewer).query(Boolean.class).single();

        if (!shown) {
            throw SocialAccessService.unavailable();
        }

        return viewer;
    }

    private List<Reading> readings(long member) {
        return jdbc.sql("""
                SELECT e.novel_id, mc.read, mc.read_duration_ms,
                       coalesce(mc.finished_at, mc.last_read_at, to_timestamp(
                           CASE WHEN mc.read THEN mc.read_changed_at ELSE mc.last_read_changed_at END / 1000.0)) AS read_time
                FROM member_chapter mc JOIN member_novel mn ON mn.id = mc.member_novel_id
                LEFT JOIN novel_editions e ON e.id = mn.edition_id
                WHERE mc.user_id = :member AND (mc.read OR mc.read_duration_ms > 0)
                """).param("member", member)
                .query((row, index) -> new Reading(row.getObject("novel_id", Long.class),
                        row.getObject("read_time", OffsetDateTime.class).toInstant(), row.getBoolean("read"),
                        row.getLong("read_duration_ms")))
                .list();
    }

    private Library library(long member) {
        // A work merged from two sources holds an edition of each: it is finished once an edition the member reads it
        // in is read to its last chapter the catalogue holds.
        Map<Long, Novel> novels = jdbc.sql("""
                SELECT n.id, n.title, n.cover_image_url, bool_or(edition.total > 0 AND edition.read = edition.total) AS finished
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
                                row.getBoolean("finished"))))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        return new Library(novels);
    }

    /** The stats of the period of {@code scope}, from every reading of the member. */
    static MemberStatsResponse compute(List<Reading> readings, Library library, Scope scope) {
        List<Read> dated = readings.stream().map(r -> new Read(r.novelId(),
                LocalDateTime.ofInstant(r.time(), scope.zone()), r.read(), r.durationMs())).toList();
        List<Read> all = dated.stream().filter(Read::read).toList();
        List<Read> period = all.stream().filter(read -> scope.covers(read.time())).toList();
        Set<LocalDate> days = period.stream().map(read -> read.time().toLocalDate()).collect(Collectors.toCollection(TreeSet::new));
        long readingTime = dated.stream().filter(read -> scope.covers(read.time())).mapToLong(Read::durationMs).sum();
        boolean owner = scope.owner();

        return new MemberStatsResponse(scope.period(), scope.period() == StatsPeriod.YEAR ? scope.today().getYear() : null,
                period.size(), completed(all, library, scope), days.size(), readingTime,
                owner ? currentStreak(all, scope.today()) : null, owner ? longestStreak(days) : null,
                months(all, scope), owner ? calendar(all, scope.today()) : null, owner ? hours(period) : null,
                topNovels(period, library));
    }

    /** The novels whose every chapter is read, the last of them within the period. */
    private static long completed(List<Read> all, Library library, Scope scope) {
        Map<Long, List<Read>> byNovel = all.stream().filter(read -> read.novelId() != null)
                .collect(Collectors.groupingBy(read -> Objects.requireNonNull(read.novelId())));

        return byNovel.entrySet().stream().filter(entry -> {
            Novel novel = library.novels().get(entry.getKey());
            LocalDateTime last = entry.getValue().stream().map(Read::time).max(Comparator.naturalOrder()).orElseThrow();

            return novel != null && novel.finished() && scope.covers(last);
        }).count();
    }

    /** The consecutive reading days up to today; a run that reached yesterday still runs. */
    private static long currentStreak(List<Read> all, LocalDate today) {
        Set<LocalDate> days = all.stream().map(read -> read.time().toLocalDate()).collect(Collectors.toSet());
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
        Map<YearMonth, Long> counts = all.stream().collect(Collectors.groupingBy(read -> YearMonth.from(read.time()),
                Collectors.counting()));
        YearMonth first = scope.period() == StatsPeriod.YEAR ? YearMonth.of(scope.today().getYear(), 1)
                : YearMonth.from(scope.today()).minusMonths(MONTHS - 1L);

        return IntStream.range(0, MONTHS).mapToObj(first::plusMonths)
                .map(month -> new StatsMonthResponse(month.toString(), counts.getOrDefault(month, 0L))).toList();
    }

    private static List<StatsDayResponse> calendar(List<Read> all, LocalDate today) {
        Map<LocalDate, Long> counts = all.stream().collect(Collectors.groupingBy(read -> read.time().toLocalDate(),
                Collectors.counting()));
        LocalDate first = today.minusDays(CALENDAR_DAYS - 1L);

        return LongStream.range(0, CALENDAR_DAYS).mapToObj(first::plusDays)
                .map(day -> new StatsDayResponse(day, counts.getOrDefault(day, 0L))).toList();
    }

    private static List<Long> hours(List<Read> period) {
        long[] counts = new long[HOURS];
        period.forEach(read -> counts[read.time().getHour()]++);

        return LongStream.of(counts).boxed().toList();
    }

    private static List<StatsNovelResponse> topNovels(List<Read> period, Library library) {
        Map<Long, Long> counts = period.stream().filter(read -> read.novelId() != null)
                .collect(Collectors.groupingBy(read -> Objects.requireNonNull(read.novelId()), Collectors.counting()));

        return counts.entrySet().stream()
                .filter(entry -> library.novels().containsKey(entry.getKey()))
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .limit(TOP_NOVELS)
                .map(entry -> {
                    Novel novel = Objects.requireNonNull(library.novels().get(entry.getKey()));

                    return new StatsNovelResponse(entry.getKey(), novel.title(), novel.coverUrl(), entry.getValue(), null);
                }).toList();
    }

    /**
     * A chapter read, or unread with time spent on it, of the work the catalogue holds its novel in, none while it
     * holds it nowhere, with the time every device spent reading it.
     */
    record Reading(@Nullable Long novelId, Instant time, boolean read, long durationMs) {}

    /** A novel read, {@code finished} once every chapter of the edition the member reads it in is read. */
    record Novel(String title, @Nullable String coverUrl, boolean finished) {}

    /** What the readings refer to: the novels read, and whether each is finished. */
    record Library(Map<Long, Novel> novels) {}

    record Scope(StatsPeriod period, ZoneId zone, LocalDate today, boolean owner) {

        boolean covers(LocalDateTime time) {
            return period == StatsPeriod.ALL || time.getYear() == today.getYear();
        }
    }

    private record Read(@Nullable Long novelId, LocalDateTime time, boolean read, long durationMs) {}
}
