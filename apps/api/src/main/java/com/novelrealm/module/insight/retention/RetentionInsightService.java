package com.novelrealm.module.insight.retention;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionGroupResponse;
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionMarkResponse;
import com.novelrealm.module.insight.retention.RetentionInsightResponse.RetentionWeekResponse;
import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.FirstStepsService;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/**
 * Follows the members after they join. The period only bounds the first steps: how long members stay is counted over
 * every member of the group, few of whom joined long enough ago in a period.
 */
@Service
@Transactional(readOnly = true)
class RetentionInsightService {

    private static final List<Integer> MARKS = List.of(1, 7, 30);
    private static final List<Integer> WEEK_MARKS = List.of(1, 2, 3, 5, 7, 14, 21, 30);
    private static final int CURVE_DAYS = 60;
    private static final int CURVE_MEMBERS = 5;
    private static final int WEEKS = 12;
    private static final int FIRST_NOVELS = 8;

    private final JdbcClient jdbc;
    private final FirstStepsService firstSteps;

    RetentionInsightService(JdbcClient jdbc, FirstStepsService firstSteps) {
        this.jdbc = jdbc;
        this.firstSteps = firstSteps;
    }

    RetentionInsightResponse retention(InsightScopeRequest scope) {
        FirstStepsResponse steps = firstSteps.firstSteps(scope);
        List<Member> members = members(scope);

        return new RetentionInsightResponse(scope.period(), marks(members, MARKS), steps.joined() - steps.opened(),
                curve(members), steps, weeks(members),
                groups(members, Member::firstNovelKey, Member::firstNovelTitle).stream().limit(FIRST_NOVELS).toList(),
                groups(members, Member::firstSource, Member::firstSource),
                groups(members, Member::language, Member::language));
    }

    /** Every member of the group. A day has no order, so the first novel of the first day is the one stored first. */
    private List<Member> members(InsightScopeRequest scope) {
        Instant now = Instant.now();

        return jdbc.sql("""
                SELECT presence.joined_at, presence.last_seen_at, u.language, first.novel_key, first.title,
                    first.source, coalesce(first.finished, 0) > 0 AS finished,
                    EXISTS (SELECT 1 FROM member_novel WHERE user_id = u.id AND favorite_at IS NOT NULL) AS keeps
                FROM insight_presence presence JOIN users u ON u.id = presence.user_id
                LEFT JOIN (
                    SELECT DISTINCT ON (reading.user_id) reading.user_id, reading.novel_key, reading.source,
                        coalesce(n.title, reading.title) AS title,
                        sum(reading.finished) OVER (PARTITION BY reading.user_id) AS finished
                    FROM insight_reading reading LEFT JOIN novels n ON n.id = reading.novel_id
                    ORDER BY reading.user_id, reading.day, reading.member_novel_id
                ) first ON first.user_id = u.id
                WHERE CAST(:team AS boolean) IS NULL OR u.team = :team
                ORDER BY u.id
                """).param("team", scope.group().team()).query((row, index) -> {
                    Instant joinedAt = row.getTimestamp("joined_at").toInstant();
                    Instant lastSeenAt = row.getTimestamp("last_seen_at").toInstant();

                    return new Member(LocalDate.ofInstant(joinedAt, ZoneOffset.UTC),
                            Duration.between(joinedAt, now).toDays(), Duration.between(joinedAt, lastSeenAt).toDays(),
                            row.getString("novel_key"), row.getString("title"), row.getString("source"),
                            row.getString("language"), row.getBoolean("finished"), row.getBoolean("keeps"));
                }).list();
    }

    private static List<RetentionMarkResponse> marks(List<Member> members, List<Integer> days) {
        return days.stream().map(day -> mark(members, day)).toList();
    }

    private static RetentionMarkResponse mark(List<Member> members, int day) {
        List<Member> joinedBefore = members.stream().filter(member -> member.daysSinceJoining() >= day).toList();

        return new RetentionMarkResponse(day,
                joinedBefore.isEmpty() ? null : share(joinedBefore, member -> member.daysStayed() >= day),
                joinedBefore.size());
    }

    private static List<Double> curve(List<Member> members) {
        return IntStream.rangeClosed(0, CURVE_DAYS).mapToObj(day -> mark(members, day))
                .takeWhile(mark -> mark.members() >= CURVE_MEMBERS)
                .map(mark -> Objects.requireNonNull(mark.share())).toList();
    }

    private static List<RetentionWeekResponse> weeks(List<Member> members) {
        return members.stream().collect(Collectors.groupingBy(Member::weekStart,
                        () -> new TreeMap<>(Comparator.<LocalDate>reverseOrder()), Collectors.toList()))
                .entrySet().stream().limit(WEEKS)
                .map(week -> new RetentionWeekResponse(week.getKey(), week.getValue().size(),
                        marks(week.getValue(), WEEK_MARKS)))
                .toList();
    }

    /** The members who share a {@code key}, the largest group first. */
    private static List<RetentionGroupResponse> groups(List<Member> members,
            Function<Member, @Nullable String> key, Function<Member, @Nullable String> label) {
        return members.stream().collect(Collectors.groupingBy(member -> Optional.ofNullable(key.apply(member))))
                .values().stream()
                .map(group -> new RetentionGroupResponse(label.apply(group.getFirst()), group.size(),
                        share(group, Member::finishedChapter), share(group, Member::keepsNovel), marks(group, MARKS)))
                .sorted(Comparator.comparingLong(RetentionGroupResponse::members).reversed().thenComparing(
                        RetentionGroupResponse::label, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static double share(List<Member> members, Predicate<Member> counted) {
        return (double) members.stream().filter(counted).count() / members.size();
    }

    /**
     * A member since they joined.
     *
     * @param daysStayed    the whole days from their registration to their last visit
     * @param firstNovelKey the first novel they read, null while they opened none
     */
    private record Member(LocalDate joinedOn, long daysSinceJoining, long daysStayed, @Nullable String firstNovelKey,
            @Nullable String firstNovelTitle, @Nullable String firstSource, @Nullable String language,
            boolean finishedChapter, boolean keepsNovel) {

        LocalDate weekStart() {
            return joinedOn.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }
    }
}
