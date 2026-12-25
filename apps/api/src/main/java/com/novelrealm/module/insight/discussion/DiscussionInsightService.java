package com.novelrealm.module.insight.discussion;

import java.util.List;

import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.discussion.DiscussionInsightResponse.DiscussedNovelResponse;
import com.novelrealm.module.insight.discussion.DiscussionInsightResponse.WritingMemberResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.module.insight.scope.MetricFilterRequest;
import com.novelrealm.module.insight.scope.MetricKind;
import com.novelrealm.module.insight.scope.MetricService;

/** Counts what members write in a period. */
@Service
@Transactional(readOnly = true)
class DiscussionInsightService {

    private static final List<MetricKind> METRICS = List.of(MetricKind.MESSAGES, MetricKind.WRITERS,
            MetricKind.PASSAGE_COMMENTS, MetricKind.CHAPTER_COMMENTS, MetricKind.REVIEWS, MetricKind.FEED_MESSAGES,
            MetricKind.REACTIONS, MetricKind.QUOTES);

    private final JdbcClient jdbc;
    private final MetricService metrics;

    DiscussionInsightService(JdbcClient jdbc, MetricService metrics) {
        this.jdbc = jdbc;
        this.metrics = metrics;
    }

    DiscussionInsightResponse discussions(InsightScopeRequest scope) {
        return new DiscussionInsightResponse(scope.period(), metrics.metrics(scope, MetricFilterRequest.none(), METRICS),
                novels(scope), members(scope));
    }

    private List<DiscussedNovelResponse> novels(InsightScopeRequest scope) {
        return written(scope, """
                SELECT novel_id, novel_title AS title, count(*) AS comments, count(DISTINCT user_id) AS members,
                    count(*) FILTER (WHERE kind = 'PASSAGE_COMMENT') AS passage_comments,
                    count(*) FILTER (WHERE kind = 'CHAPTER_COMMENT') AS chapter_comments,
                    count(*) FILTER (WHERE kind = 'REVIEW') AS reviews
                FROM insight_writing
                WHERE day BETWEEN :from AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)
                    AND kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT', 'REVIEW')
                GROUP BY novel_id, novel_title ORDER BY comments DESC, novel_title, novel_id
                """).query(new SimplePropertyRowMapper<>(DiscussedNovelResponse.class)).list();
    }

    private List<WritingMemberResponse> members(InsightScopeRequest scope) {
        return written(scope, """
                SELECT user_id AS member_id, pseudo, count(*) AS messages,
                    count(*) FILTER (WHERE kind = 'PASSAGE_COMMENT') AS passage_comments,
                    count(*) FILTER (WHERE kind = 'CHAPTER_COMMENT') AS chapter_comments,
                    count(*) FILTER (WHERE kind = 'REVIEW') AS reviews,
                    count(*) FILTER (WHERE kind IN ('POST', 'REPLY')) AS feed_messages,
                    max(written_at) AT TIME ZONE 'UTC' AS last_at
                FROM insight_writing
                WHERE day BETWEEN :from AND :to AND (CAST(:team AS boolean) IS NULL OR team = :team)
                GROUP BY user_id, pseudo ORDER BY messages DESC, last_at DESC, user_id
                """).query(new SimplePropertyRowMapper<>(WritingMemberResponse.class)).list();
    }

    private JdbcClient.StatementSpec written(InsightScopeRequest scope, String sql) {
        return jdbc.sql(sql).param("from", scope.period().from()).param("to", scope.period().to())
                .param("team", scope.group().team());
    }
}
