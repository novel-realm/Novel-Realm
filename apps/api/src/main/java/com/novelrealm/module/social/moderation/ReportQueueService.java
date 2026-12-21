package com.novelrealm.module.social.moderation;

import java.time.Instant;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
class ReportQueueService {

    private final JdbcClient jdbc;
    private final int pendingDays;

    ReportQueueService(JdbcClient jdbc, @Value("${app.community.pending-evidence-days:180}") int pendingDays) {
        if (pendingDays <= 0) throw new IllegalArgumentException("Invalid evidence lifetime");

        this.jdbc = jdbc;
        this.pendingDays = pendingDays;
    }

    /** Filter whole cases. Selecting a reason keeps the counts for other reasons visible. */
    CursorPageResponse<CaseResponse> cases(@Nullable String kind, @Nullable String reason, boolean reviewed,
            @Nullable String cursor, int limit) {
        var rows = jdbc.sql("""
                WITH counts AS (
                    SELECT kind, target_id, coalesce(reason_code, 'OTHER') AS reason, count(*) AS reports, max(id) AS latest
                    FROM social_report WHERE (reviewed_at IS NOT NULL) = :reviewed
                        AND (:kind = '' OR kind = :kind) AND target_id IS NOT NULL
                    GROUP BY kind, target_id, coalesce(reason_code, 'OTHER')
                )
                SELECT max(latest) AS id, kind, target_id, sum(reports)::bigint AS total,
                    jsonb_object_agg(reason, reports)::text AS counts
                FROM counts GROUP BY kind, target_id
                HAVING max(latest) < :before AND (:reason = '' OR bool_or(reason = :reason))
                ORDER BY id DESC LIMIT :limit
                """).param("reviewed", reviewed).param("kind", kind == null ? "" : kind)
                .param("reason", reason == null ? "" : reason).param("before", CursorPageResponse.before(cursor))
                .param("limit", CursorPageResponse.limit(limit) + 1).query((r, i) -> new CaseResponse(
                        r.getLong("id"), r.getString("kind"), r.getLong("target_id"), r.getLong("total"), r.getString("counts"))).list();

        return CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.id()));
    }

    CursorPageResponse<SubmissionResponse> submissions(long id, @Nullable String cursor, int limit) {
        var rows = jdbc.sql("""
                SELECT r.id, r.reporter_id, r.member_id, r.reason_code, r.reason, r.created_at, r.reviewed_at,
                    r.evidence::text AS snapshot, r.expired_at,
                    (SELECT count(*) FROM report_attachment a WHERE a.report_id = r.id) AS images
                FROM social_report r JOIN social_report anchor ON r.kind = anchor.kind AND r.target_id = anchor.target_id
                WHERE anchor.id = ? AND r.id <= anchor.id AND r.id < ?
                    AND (r.reviewed_at IS NULL) = (anchor.reviewed_at IS NULL) ORDER BY r.id DESC LIMIT ?
                """).params(id, CursorPageResponse.before(cursor), CursorPageResponse.limit(limit) + 1)
                .query((r, i) -> new SubmissionResponse(r.getLong("id"), r.getLong("reporter_id"), r.getLong("member_id"),
                        r.getString("reason_code"), r.getString("reason"), r.getTimestamp("created_at").toInstant(),
                        r.getObject("reviewed_at") != null, r.getString("snapshot"), r.getObject("expired_at") != null,
                        r.getInt("images"))).list();

        return CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.id()));
    }

    byte[] image(long id, int position) {
        return jdbc.sql("""
                SELECT jpeg FROM report_attachment JOIN report_image USING(source) WHERE report_id = ? AND position = ?
                """).params(id, position).query((r, i) -> r.getBytes(1)).optional().orElseThrow(SocialAccessService::unavailable);
    }

    /** New submissions after this page was loaded must remain pending. */
    void review(long id) {
        jdbc.sql("""
                UPDATE social_report r SET reviewed_at = now() FROM social_report anchor
                WHERE anchor.id = ? AND r.kind = anchor.kind AND r.target_id = anchor.target_id
                    AND r.id <= anchor.id AND r.reviewed_at IS NULL
                """).param(id).update();
    }

    @Scheduled(fixedDelayString = "PT10M")
    @Transactional
    void expire() {
        jdbc.sql("""
                WITH due AS (
                    SELECT id FROM social_report WHERE expired_at IS NULL AND
                        ((reviewed_at IS NOT NULL AND reviewed_at < now() - interval '90 days')
                        OR created_at <= coalesce(reviewed_at, now()) - make_interval(days => ?))
                    ORDER BY coalesce(reviewed_at, created_at) LIMIT 500 FOR UPDATE SKIP LOCKED
                ), expired AS (
                    UPDATE social_report SET evidence = NULL, expired_at = now(),
                        reason_code = coalesce(reason_code, 'OTHER'), reason = CASE WHEN conversation_id IS NOT NULL THEN 'OTHER' END
                    WHERE id IN (SELECT id FROM due) RETURNING id
                )
                DELETE FROM report_attachment WHERE report_id IN (SELECT id FROM expired)
                """).param(pendingDays).update();

        jdbc.sql("""
                DELETE FROM report_image WHERE source IN (
                    SELECT i.source FROM report_image i WHERE NOT EXISTS (
                        SELECT FROM report_attachment a WHERE a.source = i.source)
                    LIMIT 500 FOR UPDATE SKIP LOCKED)
                """).update();
    }

    record CaseResponse(long id, String kind, long targetId, long total, String counts) {}

    record SubmissionResponse(long id, long reporterId, long memberId, @Nullable String reasonCode,
            @Nullable String reason, Instant createdAt, boolean reviewed, @Nullable String snapshot, boolean expired, int images) {}
}
