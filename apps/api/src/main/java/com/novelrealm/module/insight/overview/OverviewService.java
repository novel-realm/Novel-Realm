package com.novelrealm.module.insight.overview;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.overview.OverviewResponse.LanguageInsightResponse;
import com.novelrealm.module.insight.overview.OverviewResponse.NewMemberResponse;
import com.novelrealm.module.insight.overview.OverviewResponse.OverviewTodoResponse;
import com.novelrealm.module.insight.scope.FirstStepsResponse;
import com.novelrealm.module.insight.scope.FirstStepsService;
import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricFilterRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricService;

/** Builds the first page of the admin space. */
@Service
@Transactional(readOnly = true)
class OverviewService {

    private static final List<MetricKind> METRICS = List.of(MetricKind.READERS, MetricKind.READING_TIME,
            MetricKind.FINISHED_CHAPTERS, MetricKind.NOVELS_READ, MetricKind.NEW_MEMBERS, MetricKind.MESSAGES);
    private static final int NEWEST_MEMBERS = 6;

    private final JdbcClient jdbc;
    private final MetricService metrics;
    private final FirstStepsService firstSteps;

    OverviewService(JdbcClient jdbc, MetricService metrics, FirstStepsService firstSteps) {
        this.jdbc = jdbc;
        this.metrics = metrics;
        this.firstSteps = firstSteps;
    }

    OverviewResponse overview(InsightScopeRequest scope) {
        FirstStepsResponse steps = firstSteps.firstSteps(scope);

        return new OverviewResponse(scope.period(), metrics.metrics(scope, MetricFilterRequest.none(), METRICS),
                todo(steps), steps, newestMembers(scope), languages(scope));
    }

    /** The reports and the duplicated novels wait for the team whatever the group and the period. */
    private OverviewTodoResponse todo(FirstStepsResponse steps) {
        return jdbc.sql("""
                SELECT (SELECT count(DISTINCT (kind, target_id)) FROM social_report
                        WHERE reviewed_at IS NULL AND expired_at IS NULL) AS reports,
                    (SELECT count(DISTINCT title_key) FROM duplicated_novel) AS duplicated_novels
                """).query((row, index) -> new OverviewTodoResponse(row.getLong("reports"),
                        row.getLong("duplicated_novels"), steps.joined() - steps.opened())).single();
    }

    /** Their reading counts since they joined. The title a private profile started with never leaves the server. */
    private List<NewMemberResponse> newestMembers(InsightScopeRequest scope) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                WITH newest AS (
                    SELECT id, pseudo, created_at FROM users
                    WHERE deleted_at IS NULL AND created_at::date BETWEEN :from AND :to
                        AND (CAST(:team AS boolean) IS NULL OR team = :team)
                    ORDER BY created_at DESC, id DESC LIMIT :limit
                )
                SELECT newest.id, newest.pseudo, newest.created_at AT TIME ZONE 'UTC' AS joined_at, first.source,
                    CASE WHEN preference.private_profile THEN NULL ELSE first.title END AS title,
                    total.finished, total.read_ms
                FROM newest LEFT JOIN social_preference preference ON preference.user_id = newest.id
                LEFT JOIN LATERAL (
                    SELECT reading.source, coalesce(n.title, reading.title) AS title
                    FROM insight_reading reading LEFT JOIN novels n ON n.id = reading.novel_id
                    WHERE reading.user_id = newest.id ORDER BY reading.day, reading.member_novel_id LIMIT 1
                ) first ON true
                LEFT JOIN LATERAL (
                    SELECT sum(finished) AS finished, sum(read_ms) AS read_ms
                    FROM insight_reading WHERE user_id = newest.id
                ) total ON true
                ORDER BY newest.created_at DESC, newest.id DESC
                """).param("from", period.from()).param("to", period.to()).param("team", scope.group().team())
                .param("limit", NEWEST_MEMBERS)
                .query((row, index) -> new NewMemberResponse(row.getLong("id"), row.getString("pseudo"),
                        row.getTimestamp("joined_at").toInstant(), row.getString("title"), row.getString("source"),
                        row.getLong("finished"), row.getLong("read_ms"))).list();
    }

    private List<LanguageInsightResponse> languages(InsightScopeRequest scope) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                SELECT u.language, count(*) AS active, count(*) FILTER (WHERE u.created_at::date >= :from) AS joined,
                    count(reading.user_id) AS readers, coalesce(sum(reading.read_ms), 0) AS read_ms,
                    coalesce(sum(reading.finished), 0) AS finished, coalesce(sum(writing.messages), 0) AS messages
                FROM insight_presence presence JOIN users u ON u.id = presence.user_id
                LEFT JOIN (
                    SELECT user_id, sum(read_ms) AS read_ms, sum(finished) AS finished
                    FROM insight_reading WHERE day BETWEEN :from AND :to GROUP BY user_id
                ) reading ON reading.user_id = u.id
                LEFT JOIN (
                    SELECT user_id, count(*) AS messages
                    FROM insight_writing WHERE day BETWEEN :from AND :to GROUP BY user_id
                ) writing ON writing.user_id = u.id
                WHERE (presence.last_seen_at AT TIME ZONE 'UTC')::date >= :from
                    AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                GROUP BY u.language ORDER BY active DESC, u.language NULLS LAST
                """).param("from", period.from()).param("to", period.to()).param("team", scope.group().team())
                .query((row, index) -> new LanguageInsightResponse(row.getString("language"), row.getLong("active"),
                        row.getLong("joined"), row.getLong("readers"), row.getLong("read_ms"),
                        row.getLong("finished"), row.getLong("messages"))).list();
    }
}
