package com.novelrealm.module.moderation.casefile;

import java.util.Comparator;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.moderation.casefile.ModerationCaseDetailResponse.ThreadLineResponse;

/** Reads what was said around a reported message. Of a private conversation it reads nothing. */
@Service
@Transactional(readOnly = true)
class CaseThreadService {

    private static final int MAX_LINES = 8;

    /** The message that opens the discussion, the reported one, then those closest to it. */
    private static final String THREAD = """
            WITH line AS (
                SELECT m.id, m.user_id AS member_id, m.parent_id IS NULL AS opening, m.id = :target AS reported,
                    CASE WHEN m.deleted_at IS NULL OR m.hidden_at IS NOT NULL THEN m.body END AS body
                FROM chapter_comment m WHERE :kind = 'CHAPTER_COMMENT' AND (m.id = :thread OR m.parent_id = :thread)
                UNION ALL
                SELECT a.id, a.user_id, a.parent_id IS NULL, a.id = :target,
                    CASE WHEN a.deleted_at IS NULL OR a.hidden_at IS NOT NULL THEN a.body END
                FROM passage_annotation a WHERE :kind = 'PASSAGE_COMMENT' AND a.kind = 'COMMENT' AND NOT a.is_private
                    AND (a.id = :thread OR a.parent_id = :thread)
                UNION ALL
                SELECT p.id, p.author_id, true, :kind = 'POST', coalesce(nullif(p.body, ''), v.body, q.quoted_text)
                FROM social_post p LEFT JOIN review v ON v.id = p.review_id LEFT JOIN passage_annotation q ON q.id = p.quote_id
                WHERE :kind IN ('POST', 'REPLY') AND p.id = :thread
                UNION ALL
                SELECT y.id, y.author_id, false, :kind = 'REPLY' AND y.id = :target, nullif(y.body, '')
                FROM social_reply y WHERE :kind IN ('POST', 'REPLY') AND y.post_id = :thread
                    AND (:kind = 'POST' OR NOT EXISTS (SELECT FROM social_reply WHERE id = :target)
                        OR coalesce(y.parent_id, y.id) = (
                            SELECT coalesce(parent_id, id) FROM social_reply WHERE id = :target))
                UNION ALL
                SELECT :target, :member, false, true, NULL
                WHERE :kind = 'REPLY' AND NOT EXISTS (SELECT 1 FROM social_reply WHERE id = :target)
            ), placed AS (
                SELECT *, row_number() OVER (ORDER BY opening DESC, id) AS place FROM line)
            SELECT l.member_id, u.pseudo, nullif(btrim(l.body), '') AS body, l.reported, l.place
            FROM placed l JOIN users u ON u.id = l.member_id
            ORDER BY l.opening DESC, abs(l.place - (SELECT place FROM placed WHERE reported)), l.place LIMIT :lines
            """;

    private final JdbcClient jdbc;

    CaseThreadService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The reported line says what was reported, whatever its author made of it since. */
    List<ThreadLineResponse> around(OpenCaseProjection open) {
        return switch (open.summary().kind()) {
            case CONVERSATION -> List.of();
            case MEMBER, REVIEW, MESSAGE -> List.of(reported(open));
            case CHAPTER_COMMENT, PASSAGE_COMMENT, POST, REPLY ->
                open.place().threadId() == null ? List.of(reported(open)) : thread(open, open.place().threadId());
        };
    }

    private List<ThreadLineResponse> thread(OpenCaseProjection open, long thread) {
        return jdbc.sql(THREAD).param("kind", open.summary().kind().name()).param("target", open.targetId())
                .param("member", open.summary().memberId()).param("thread", thread).param("lines", MAX_LINES)
                .query((row, index) -> new PlacedLine(new ThreadLineResponse(row.getLong("member_id"), row.getString("pseudo"),
                        row.getString("body"), row.getBoolean("reported")), row.getLong("place"))).list().stream().sorted(Comparator.comparingLong(PlacedLine::place))
                .map(placed -> placed.line().reported() ? reported(open) : placed.line())
                .toList();
    }

    private static ThreadLineResponse reported(OpenCaseProjection open) {
        ModerationCaseResponse summary = open.summary();

        return new ThreadLineResponse(summary.memberId(), summary.pseudo(), summary.excerpt(), true);
    }

    private record PlacedLine(ThreadLineResponse line, long place) {}
}
