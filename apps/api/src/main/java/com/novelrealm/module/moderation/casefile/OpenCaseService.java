package com.novelrealm.module.moderation.casefile;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/** Gathers the reports neither reviewed nor expired by what they are about. */
@Service
@Transactional(readOnly = true)
public class OpenCaseService {

    /** The words come from the evidence of the newest report: a conversation has none there, whoever asks. */
    private static final String CASES = """
            WITH open_report AS (
                SELECT * FROM social_report WHERE reviewed_at IS NULL AND expired_at IS NULL
                    AND (CAST(:kind AS varchar) IS NULL OR (kind = :kind AND target_id = :target))),
            waiting AS (
                SELECT kind, target_id, min(id) AS oldest, max(id) AS newest, count(*) AS reports,
                    min(created_at) AS reported_at
                FROM open_report GROUP BY kind, target_id HAVING min(id) > :after ORDER BY min(id) LIMIT :limit)
            SELECT w.*, r.member_id, u.pseudo, coalesce(given.reason_code, 'OTHER') AS reason,
                nullif(btrim(coalesce(nullif(r.evidence ->> 'body', ''), r.evidence ->> 'review', r.evidence ->> 'quoted_text',
                    r.evidence ->> 'quote_text', r.evidence ->> 'bio')), '') AS excerpt
            FROM waiting w JOIN social_report r ON r.id = w.newest JOIN users u ON u.id = r.member_id
            LEFT JOIN LATERAL (
                SELECT o.reason_code FROM open_report o
                WHERE o.kind = w.kind AND o.target_id = w.target_id AND o.reason_code IS NOT NULL
                GROUP BY o.reason_code ORDER BY count(*) DESC, max(o.id) DESC LIMIT 1) given ON true
            ORDER BY w.oldest
            """;

    /** What is gone since the report is placed by its evidence. */
    private static final String PLACE = """
            SELECT n.id AS novel_id, n.title AS novel_title, c.chapter_number AS chapter,
                coalesce((SELECT max(held) FROM (
                    SELECT count(*) AS held FROM chapters WHERE novel_id = n.id GROUP BY edition_id) edition), 0) AS chapters,
                coalesce(m.spoiler, a.spoiler, y.spoiler, v.spoiler, false) AS marked,
                coalesce(p.kind = 'QUOTE', false) AS quote_post,
                p.id IS NULL OR p.deleted_at IS NOT NULL AS withdrawn,
                coalesce(m.parent_id, m.id, a.parent_id, a.id, p.id) AS thread_id
            FROM social_report r
            LEFT JOIN chapter_comment m ON r.kind = 'CHAPTER_COMMENT' AND m.id = r.target_id
            LEFT JOIN social_reply y ON r.kind = 'REPLY' AND y.id = r.target_id
            LEFT JOIN passage_annotation a ON r.kind = 'PASSAGE_COMMENT' AND a.id = r.target_id
            LEFT JOIN social_post p ON p.id = CASE r.kind WHEN 'POST' THEN r.target_id WHEN 'REPLY' THEN r.post_id END
            LEFT JOIN review v ON r.kind = 'REVIEW' AND v.id = r.target_id
            LEFT JOIN chapters c ON c.id = coalesce(m.chapter_id, a.chapter_id, p.chapter_id,
                CASE WHEN p.id IS NULL THEN CAST(r.evidence ->> 'chapter_id' AS bigint) END)
            LEFT JOIN novels n ON n.id = coalesce(c.novel_id, p.novel_id, v.novel_id,
                CASE WHEN p.id IS NULL THEN CAST(r.evidence ->> 'novel_id' AS bigint) END)
            WHERE r.id = ?
            """;

    private final JdbcClient jdbc;

    OpenCaseService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The case one of the open reports belongs to. */
    public Optional<OpenCaseProjection> find(long reportId) {
        return jdbc.sql("SELECT kind, target_id FROM social_report WHERE id = ? AND reviewed_at IS NULL AND expired_at IS NULL")
                .param(reportId).query((row, index) -> new ReportedTarget(Target.valueOf(row.getString("kind")), row.getLong("target_id")))
                .optional().flatMap(reported -> about(reported.kind(), reported.id()));
    }

    /** The case about a message, a member or a conversation. */
    public Optional<OpenCaseProjection> about(Target kind, long target) {
        return cases(new ReportedTarget(kind, target), 0, 1).stream().findFirst()
                .map(waiting -> new OpenCaseProjection(waiting.summary(), target, waiting.oldestReport(), place(waiting.summary().id())));
    }

    /** The oldest cases whose first report comes after {@code after}. */
    List<WaitingCase> waiting(long after, int limit) {
        return cases(null, after, limit);
    }

    private List<WaitingCase> cases(@Nullable ReportedTarget target, long after, int limit) {
        return jdbc.sql(CASES).param("kind", target == null ? null : target.kind().name())
                .param("target", target == null ? null : target.id()).param("after", after).param("limit", limit)
                .query((row, index) -> new WaitingCase(summary(row), row.getLong("oldest"))).list();
    }

    private static ModerationCaseResponse summary(ResultSet row) throws SQLException {
        return new ModerationCaseResponse(row.getLong("newest"), Target.valueOf(row.getString("kind")),
                ReportReason.valueOf(row.getString("reason")), row.getString("excerpt"), row.getLong("member_id"),
                row.getString("pseudo"), row.getLong("reports"), row.getTimestamp("reported_at").toInstant());
    }

    private CasePlaceProjection place(long report) {
        return jdbc.sql(PLACE).param(report).query(CasePlaceProjection.class).single();
    }

    record WaitingCase(ModerationCaseResponse summary, long oldestReport) {}

    private record ReportedTarget(Target kind, long id) {}
}
