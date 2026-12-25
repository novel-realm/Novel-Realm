package com.novelrealm.module.insight.discussion;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.insight.scope.InsightScopeRequest;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** Lists what members wrote, newest first. */
@Service
@Transactional(readOnly = true)
class WrittenMessageService {

    private static final int MIN_PAGE_SIZE = 1;
    private static final int MAX_PAGE_SIZE = 100;

    private static final String COVERED = """
            WHERE w.user_id = :member OR (CAST(:member AS bigint) IS NULL AND w.day BETWEEN :from AND :to
                AND (CAST(:team AS boolean) IS NULL OR w.team = :team))
            """;

    private static final String COUNT = "SELECT count(*) FROM insight_writing w " + COVERED;

    /** The messages of one member are a page about them, which names no novel once their profile is private. */
    private static final String PAGE = """
            SELECT w.kind, w.id, w.user_id AS member_id, w.pseudo, nullif(w.body, '') AS body, w.spoiler, w.hidden,
                CASE WHEN place.named THEN w.novel_id END AS novel_id,
                CASE WHEN place.named THEN w.novel_title END AS novel_title,
                w.chapter_number AS chapter, w.rating, w.written_at AT TIME ZONE 'UTC' AS written_at
            FROM insight_writing w LEFT JOIN social_preference s ON s.user_id = w.user_id
            CROSS JOIN LATERAL (
                SELECT CAST(:member AS bigint) IS NULL OR s.private_profile IS NOT TRUE AS named) place
            """ + COVERED + """
            ORDER BY w.written_at DESC, w.kind, w.id DESC LIMIT :size OFFSET :skipped
            """;

    private final JdbcClient jdbc;

    WrittenMessageService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    WrittenMessagePageResponse messages(InsightScopeRequest scope, @Nullable Long memberId, int page, int size) {
        if (page < 0) {
            throw new ApiException(Platform.INVALID_PARAMETER, Map.of("name", "page"));
        }

        if (size < MIN_PAGE_SIZE || size > MAX_PAGE_SIZE) {
            throw new ApiException(Platform.PAGE_SIZE_OUT_OF_RANGE, Map.of("min", MIN_PAGE_SIZE, "max", MAX_PAGE_SIZE));
        }

        List<WrittenMessageResponse> messages = written(PAGE, scope, memberId).param("size", size)
                .param("skipped", (long) page * size).query(new SimplePropertyRowMapper<>(WrittenMessageResponse.class)).list();
        long total = written(COUNT, scope, memberId).query(Long.class).single();

        return new WrittenMessagePageResponse(messages, total);
    }

    private JdbcClient.StatementSpec written(String sql, InsightScopeRequest scope, @Nullable Long memberId) {
        return jdbc.sql(sql).param("member", memberId).param("from", scope.period().from()).param("to", scope.period().to())
                .param("team", scope.group().team());
    }
}
