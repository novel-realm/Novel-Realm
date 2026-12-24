package com.novelrealm.module.insight.novel;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.scope.InsightPeriodResponse;
import com.novelrealm.module.insight.scope.InsightScopeRequest;

/** Ranks the chapters members talk about. */
@Service
@Transactional(readOnly = true)
class ChapterInsightService {

    // The mapper query(ChapterInsightResponse.class) uses, typed without the null of a single column.
    private static final RowMapper<ChapterInsightResponse> CHAPTERS =
            new SimplePropertyRowMapper<>(ChapterInsightResponse.class);

    private final JdbcClient jdbc;

    ChapterInsightService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The chapters that drew a comment, a reaction or a quote in the period, of one novel or of all. */
    List<ChapterInsightResponse> chapters(InsightScopeRequest scope, @Nullable Long novelId) {
        InsightPeriodResponse period = scope.period();

        return jdbc.sql("""
                WITH drawn AS (
                    SELECT kind, user_id, team, novel_id, chapter_id, chapter_number, day, written_at AS at, spoiler
                    FROM insight_writing WHERE kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT')
                    UNION ALL
                    SELECT kind, user_id, team, novel_id, chapter_id, chapter_number, day, created_at, false
                    FROM insight_mark
                )
                SELECT drawn.novel_id, n.title AS novel_title, drawn.chapter_id, drawn.chapter_number AS chapter,
                    count(*) FILTER (WHERE drawn.kind = 'PASSAGE_COMMENT') AS passage_comments,
                    count(*) FILTER (WHERE drawn.kind = 'CHAPTER_COMMENT') AS chapter_comments,
                    count(*) FILTER (WHERE drawn.kind = 'REACTION') AS reactions,
                    count(*) FILTER (WHERE drawn.kind = 'QUOTE') AS quotes,
                    count(*) FILTER (WHERE drawn.spoiler) AS spoilers,
                    count(DISTINCT drawn.user_id) AS members, max(drawn.at) AT TIME ZONE 'UTC' AS last_at
                FROM drawn JOIN novels n ON n.id = drawn.novel_id
                WHERE drawn.day BETWEEN :from AND :to AND (CAST(:team AS boolean) IS NULL OR drawn.team = :team)
                  AND (CAST(:novel AS bigint) IS NULL OR drawn.novel_id = :novel)
                GROUP BY drawn.novel_id, n.title, drawn.chapter_id, drawn.chapter_number
                ORDER BY count(*) FILTER (WHERE drawn.kind IN ('PASSAGE_COMMENT', 'CHAPTER_COMMENT')) DESC,
                    reactions DESC, last_at DESC, drawn.chapter_id
                """).param("from", period.from()).param("to", period.to()).param("team", scope.group().team())
                .param("novel", novelId).query(CHAPTERS).list();
    }
}
