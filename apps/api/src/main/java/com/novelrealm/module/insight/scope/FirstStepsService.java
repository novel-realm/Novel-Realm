package com.novelrealm.module.insight.scope;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts the first steps of the members who joined in a period, for the overview and the retention page. */
@Service
@Transactional(readOnly = true)
public class FirstStepsService {

    private final JdbcClient jdbc;

    FirstStepsService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public FirstStepsResponse firstSteps(InsightScopeRequest scope) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                SELECT count(*) AS joined, count(*) FILTER (WHERE days > 0) AS opened,
                    count(*) FILTER (WHERE finished > 0) AS finished,
                    count(*) FILTER (WHERE finished > 0 AND days > 1) AS read_two_days,
                    count(*) FILTER (WHERE finished > 0 AND days > 1 AND keeps) AS kept_novel
                FROM (
                    SELECT count(DISTINCT reading.day) AS days, coalesce(sum(reading.finished), 0) AS finished,
                        EXISTS (SELECT 1 FROM member_novel WHERE user_id = u.id AND favorite_at IS NOT NULL) AS keeps
                    FROM users u LEFT JOIN insight_reading reading ON reading.user_id = u.id
                    WHERE u.deleted_at IS NULL AND u.created_at::date BETWEEN :from AND :to
                        AND (CAST(:team AS boolean) IS NULL OR u.team = :team)
                    GROUP BY u.id
                ) newcomer
                """).param("from", period.from()).param("to", period.to()).param("team", scope.group().team())
                .query((row, index) -> new FirstStepsResponse(row.getLong("joined"), row.getLong("opened"),
                        row.getLong("finished"), row.getLong("read_two_days"), row.getLong("kept_novel"))).single();
    }
}
