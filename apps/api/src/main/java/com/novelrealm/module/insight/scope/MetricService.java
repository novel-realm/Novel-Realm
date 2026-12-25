package com.novelrealm.module.insight.scope;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts the figures every page shows, from the insight views. */
@Service
@Transactional(readOnly = true)
public class MetricService {

    private final JdbcClient jdbc;

    MetricService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The figures asked for, in the order they are asked. */
    public List<MetricResponse> metrics(InsightScopeRequest scope, MetricFilterRequest filter, List<MetricKind> kinds) {
        return kinds.stream().map(kind -> metric(scope, filter, kind)).toList();
    }

    private MetricResponse metric(InsightScopeRequest scope, MetricFilterRequest filter, MetricKind kind) {
        InsightPeriodResponse period = scope.period();
        LocalDate previousFrom = period.from().minusDays(period.days());
        LocalDate trackedSince = trackedSince(kind);
        List<Count> counts = counts(scope, filter, kind);

        if (trackedSince == null || trackedSince.isAfter(previousFrom)) {
            return new MetricResponse(kind, total(counts, true), null, daily(counts, period.from(), period.days()),
                    List.of(), trackedSince);
        }

        return new MetricResponse(kind, total(counts, true), total(counts, false),
                daily(counts, period.from(), period.days()), daily(counts, previousFrom, period.days()), trackedSince);
    }

    /** The first day anyone's figure was kept, whoever and whatever the page covers. */
    private @Nullable LocalDate trackedSince(MetricKind kind) {
        return jdbc.sql("SELECT min(day) FROM (SELECT day FROM " + kind.facts + " GROUP BY day HAVING " + kind.value
                + " > 0) kept").query(LocalDate.class).optional().orElse(null);
    }

    /** One count per day of the period and of the one before, and one without a day for the whole of each. */
    private List<Count> counts(InsightScopeRequest scope, MetricFilterRequest filter, MetricKind kind) {
        InsightPeriodResponse period = scope.period();
        String narrowed = Stream.of(filter.memberId() == null ? "" : " AND user_id = :member",
                filter.novelId() == null ? "" : " AND novel_id = :novel",
                filter.source() == null ? "" : " AND source = :source").collect(Collectors.joining());

        return jdbc.sql("""
                SELECT current, day, CAST(%s AS bigint) AS value
                FROM (SELECT *, day >= :from AS current FROM %s) fact
                WHERE day BETWEEN :previousFrom AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)%s
                GROUP BY GROUPING SETS ((current, day), (current))
                """.formatted(kind.value, kind.facts, narrowed))
                .param("from", period.from()).param("to", period.to())
                .param("previousFrom", period.from().minusDays(period.days())).param("team", scope.group().team())
                .param("member", filter.memberId()).param("novel", filter.novelId()).param("source", filter.source())
                .query((row, index) -> new Count(row.getBoolean("current"), row.getObject("day", LocalDate.class),
                        row.getLong("value"))).list();
    }

    private static long total(List<Count> counts, boolean current) {
        return counts.stream().filter(count -> count.day() == null && count.current() == current)
                .mapToLong(Count::value).sum();
    }

    private static List<Long> daily(List<Count> counts, LocalDate from, int days) {
        Map<LocalDate, Long> byDay = counts.stream().filter(count -> count.day() != null)
                .collect(Collectors.toMap(Count::day, Count::value));

        return from.datesUntil(from.plusDays(days)).map(day -> byDay.getOrDefault(day, 0L)).toList();
    }

    private record Count(boolean current, @Nullable LocalDate day, long value) {}
}
