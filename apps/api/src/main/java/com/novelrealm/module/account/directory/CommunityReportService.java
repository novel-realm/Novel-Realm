package com.novelrealm.module.account.directory;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.user.UserRepository;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** The target id survives withdrawal. The two live references drive the visibility of the feed, the id that of the rest. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CommunityReportService {

    public enum Target { MEMBER, POST, REPLY, CHAPTER_COMMENT, PASSAGE_COMMENT, REVIEW, MESSAGE, CONVERSATION }

    /** Nothing has this id: it stands in an empty list, which a {@code not in} of JPQL cannot take. */
    private static final long NOTHING = 0L;

    private final JdbcClient jdbc;
    private final CommunityPolicyService policy;
    private final ReportMediaService media;
    private final UserRepository users;

    CommunityReportService(JdbcClient jdbc, CommunityPolicyService policy, ReportMediaService media, UserRepository users) {
        this.jdbc = jdbc;
        this.policy = policy;
        this.media = media;
        this.users = users;
    }

    /**
     * The caller locks and checks the target in its own domain before submitting the report. A reader has one open
     * report per target: sending it again confirms it after a lost response, and never stores another reason.
     */
    public void submit(long viewer, long author, Target kind, long target, @Nullable Long parent,
            @Nullable String reason, @Nullable String detail) {
        if (viewer == author || (reason == null && detail == null)) throw new ApiException(Platform.INVALID_PARAMETER, Map.of("name", "reasonCode"));

        if ("IMPERSONATION".equals(reason) && kind != Target.MEMBER
                || "SPOILER".equals(reason) && (kind == Target.MEMBER || kind == Target.MESSAGE || kind == Target.CONVERSATION)) {
            throw new ApiException(Platform.INVALID_PARAMETER, Map.of("name", "reasonCode"));
        }

        Long post = kind == Target.POST ? Long.valueOf(target) : kind == Target.REPLY ? parent : null;
        Long conversation = kind == Target.CONVERSATION ? Long.valueOf(target) : kind == Target.MESSAGE ? parent : null;
        // Taking the open report waits for a review under way, which leaves room for a new one once it is committed.
        var submission = jdbc.sql("""
                INSERT INTO social_report AS r(reporter_id, member_id, kind, target_id, post_id, reply_id, conversation_id, reason_code, reason)
                VALUES (:viewer, :author, :kind, :target, :post, :reply, :conversation, :reason, :detail)
                ON CONFLICT (reporter_id, kind, target_id) WHERE reviewed_at IS NULL AND expired_at IS NULL
                    DO UPDATE SET reason = r.reason
                RETURNING id, old.id IS NOT NULL AS pending,
                    reason_code IS NOT DISTINCT FROM :reason AND reason IS NOT DISTINCT FROM :detail AS same
                """).param("viewer", viewer).param("author", author).param("kind", kind.name()).param("target", target)
                .param("post", post).param("reply", kind == Target.REPLY ? target : null).param("conversation", conversation)
                .param("reason", reason).param("detail", detail).query(Submission.class).single();

        if (submission.pending()) {
            // Their behaviour goes on after the report, so the reader must know that new facts were not sent.
            if (!submission.same() && (kind == Target.MEMBER || kind == Target.CONVERSATION)) {
                throw new ApiException(AccountErrorKind.ALREADY_REPORTED);
            }

            return;
        }

        policy.record(viewer, CommunityPolicyService.Action.REPORT);
        long report = submission.id();
        String snapshot = jdbc.sql("SELECT to_jsonb(e)::text FROM (" + evidence(kind) + ") e")
                .param("target", target).query(String.class).optional()
                .orElseThrow(() -> new ApiException(Platform.RESOURCE_NOT_FOUND));
        jdbc.sql("UPDATE social_report SET evidence = CAST(? AS jsonb) WHERE id = ?").params(snapshot, report).update();
        media.preserve(report, kind, target);
    }

    /**
     * Takes the open reports of a target out of the queue: a moderator answered them by acting on it. A member who
     * removes their own words settles nothing, as the evidence stays to be read.
     *
     * @return the reports it settled, oldest first, none when another moderator just did
     */
    public List<Long> settle(Target kind, long target) {
        return jdbc.sql("""
                WITH settled AS (
                    UPDATE social_report SET reviewed_at = now() WHERE id IN (
                        SELECT id FROM social_report WHERE kind = ? AND target_id = ? AND reviewed_at IS NULL
                        ORDER BY id FOR UPDATE)
                    RETURNING id)
                SELECT id FROM settled ORDER BY id
                """).params(kind.name(), target).query((row, index) -> row.getLong("id")).list();
    }

    /**
     * Puts settled reports back in the queue. A reader who reported the target again since keeps that report alone, and
     * a report whose evidence is gone stays settled.
     */
    public void reopen(Collection<Long> settled) {
        if (settled.isEmpty()) {
            return;
        }

        jdbc.sql("""
                UPDATE social_report r SET reviewed_at = NULL WHERE r.id IN (:settled) AND r.expired_at IS NULL
                    AND NOT EXISTS (SELECT 1 FROM social_report again WHERE again.reporter_id = r.reporter_id
                        AND again.kind = r.kind AND again.target_id = r.target_id
                        AND again.reviewed_at IS NULL AND again.expired_at IS NULL)
                """).param("settled", settled).update();
    }

    /**
     * What {@code reader} reported of a kind: it leaves everything they read, reviewed or not, as a reported post does.
     * Never empty, to bind to a {@code not in}; an anonymous reader reported nothing.
     */
    public Collection<Long> reportedBy(@Nullable Long reader, Target kind) {
        List<Long> reported = reader == null ? List.of() : users.reportedBy(reader, kind.name());

        return reported.isEmpty() ? List.of(NOTHING) : reported;
    }

    /** Project only reportable fields. A conversation report has no access to the transcript. */
    private static String evidence(Target kind) {
        return switch (kind) {
            case CONVERSATION -> "SELECT :target AS conversation_id";
            case MESSAGE -> """
                    SELECT kind, body, is_spoiler, gif_url, novel_title, chapter_number, quote_text, quote_spoiler, post_id, cover_url,
                        created_at, removed_at FROM dm_message WHERE id = :target
                    """;
            case MEMBER -> "SELECT pseudo, bio, avatar_url, banner_url FROM users WHERE id = :target";
            case POST -> """
                    SELECT p.body, p.kind, p.novel_id, p.chapter_id, p.published_at, p.updated_at, p.gif_url,
                        (SELECT jsonb_agg(jsonb_build_object('userId', mentioned_user_id, 'handle', handle) ORDER BY id)
                            FROM comment_mention WHERE source_kind = 'POST' AND source_id = p.id) AS mentions,
                        q.quoted_text, c.design, c.photo_url,
                        p.is_spoiler, q.spoiler AS quote_spoiler, social_post_marked(p.is_spoiler, q.spoiler, r.spoiler) AS marked,
                        r.rating, r.body AS review, (SELECT jsonb_agg(jsonb_build_object('url', url, 'alt', alt) ORDER BY position)
                        FROM social_media WHERE post_id = p.id) AS images
                    FROM social_post p LEFT JOIN passage_annotation q ON q.id = p.quote_id
                    LEFT JOIN quote_card c ON c.quote_id = p.quote_id LEFT JOIN review r ON r.id = p.review_id
                    WHERE p.id = :target AND p.deleted_at IS NULL
                    """;
            case REPLY -> """
                    SELECT r.body, r.post_id, r.parent_id, r.published_at, r.gif_url, r.spoiler AS is_spoiler,
                        CASE WHEN r.parent_id IS NULL THEN p.body ELSE root.body END AS parent_body
                    FROM social_reply r LEFT JOIN social_reply root ON root.id = r.parent_id AND root.deleted_at IS NULL
                    JOIN social_post p ON p.id = r.post_id WHERE r.id = :target AND r.deleted_at IS NULL
                    """;
            case REVIEW -> "SELECT body, rating, spoiler AS is_spoiler, novel_id, updated_at FROM review WHERE id = :target";
            case CHAPTER_COMMENT -> comment("chapter_comment", "");
            case PASSAGE_COMMENT -> comment("passage_annotation", ", c.block_index, c.text_hash");
        };
    }

    private static String comment(String table, String extra) {
        return """
                SELECT c.body, c.gif_url, c.spoiler AS is_spoiler, c.chapter_id, c.created_at, c.parent_id, p.body AS parent_body %s
                FROM %s c LEFT JOIN %s p ON p.id = c.parent_id AND p.deleted_at IS NULL
                WHERE c.id = :target AND c.deleted_at IS NULL
                """.formatted(extra, table, table);
    }

    private record Submission(long id, boolean pending, boolean same) {}
}
