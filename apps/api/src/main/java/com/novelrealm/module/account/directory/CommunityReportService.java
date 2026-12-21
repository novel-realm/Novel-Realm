package com.novelrealm.module.account.directory;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** The target id survives withdrawal. Only the two live references drive personal feed visibility. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CommunityReportService {

    public enum Target { MEMBER, POST, REPLY, CHAPTER_COMMENT, PASSAGE_COMMENT, REVIEW, MESSAGE, CONVERSATION }

    private final JdbcClient jdbc;
    private final CommunityPolicyService policy;
    private final ReportMediaService media;

    CommunityReportService(JdbcClient jdbc, CommunityPolicyService policy, ReportMediaService media) {
        this.jdbc = jdbc;
        this.policy = policy;
        this.media = media;
    }

    /** The caller locks and checks the target in its own domain before submitting the report. */
    public boolean submit(long viewer, long author, Target kind, long target, @Nullable Long parent,
            @Nullable String reason, @Nullable String detail) {
        if (viewer == author || (reason == null && detail == null)) throw new ApiException(Platform.INVALID_PARAMETER, Map.of("name", "reasonCode"));

        if ("IMPERSONATION".equals(reason) && kind != Target.MEMBER
                || "SPOILER".equals(reason) && (kind == Target.MEMBER || kind == Target.MESSAGE || kind == Target.CONVERSATION)) {
            throw new ApiException(Platform.INVALID_PARAMETER, Map.of("name", "reasonCode"));
        }

        Long post = kind == Target.POST ? Long.valueOf(target) : kind == Target.REPLY ? parent : null;
        Long conversation = kind == Target.CONVERSATION ? Long.valueOf(target) : kind == Target.MESSAGE ? parent : null;
        var id = jdbc.sql("""
                INSERT INTO social_report(reporter_id, member_id, kind, target_id, post_id, reply_id, conversation_id, reason_code, reason)
                VALUES (:viewer, :author, :kind, :target, :post, :reply, :conversation, :reason, :detail)
                ON CONFLICT DO NOTHING RETURNING id
                """).param("viewer", viewer).param("author", author).param("kind", kind.name()).param("target", target)
                .param("post", post).param("reply", kind == Target.REPLY ? target : null).param("conversation", conversation)
                .param("reason", reason).param("detail", detail).query(Long.class).optional();

        if (id.isEmpty()) return false;

        policy.record(viewer, CommunityPolicyService.Action.REPORT);
        long report = id.get();
        String snapshot = jdbc.sql("SELECT to_jsonb(e)::text FROM (" + evidence(kind) + ") e")
                .param("target", target).param("viewer", viewer).query(String.class).optional()
                .orElseThrow(() -> new ApiException(Platform.RESOURCE_NOT_FOUND));
        jdbc.sql("UPDATE social_report SET evidence = CAST(? AS jsonb) WHERE id = ?").params(snapshot, report).update();
        media.preserve(report, kind, target);

        return true;
    }

    /** Project only reportable fields. A conversation report has no access to the transcript. */
    private static String evidence(Target kind) {
        return switch (kind) {
            case CONVERSATION -> "SELECT :target AS conversation_id";
            case MESSAGE -> """
                    SELECT kind, body, gif_url, novel_title, chapter_number, quote_text, quote_spoiler, post_id, cover_url,
                        created_at, removed_at FROM dm_message WHERE id = :target
                    """;
            case MEMBER -> "SELECT pseudo, bio, avatar_url, banner_url FROM users WHERE id = :target";
            case POST -> """
                    SELECT p.body, p.kind, p.novel_id, p.chapter_id, p.published_at, q.quoted_text, c.design, c.photo_url,
                        p.is_spoiler, q.is_spoiler AS quote_spoiler, (p.is_spoiler OR coalesce(q.is_spoiler, false)) AS marked,
                        r.rating, r.body AS review, (SELECT jsonb_agg(jsonb_build_object('url', url, 'alt', alt) ORDER BY position)
                        FROM social_media WHERE post_id = p.id) AS images
                    FROM social_post p LEFT JOIN passage_annotation q ON q.id = p.quote_id
                    LEFT JOIN quote_card c ON c.quote_id = p.quote_id LEFT JOIN review r ON r.id = p.review_id
                    WHERE p.id = :target AND p.deleted_at IS NULL
                    """;
            case REPLY -> """
                    SELECT r.body, r.post_id, r.published_at, p.body AS parent_body FROM social_reply r
                    JOIN social_post p ON p.id = r.post_id WHERE r.id = :target
                    """;
            case REVIEW -> "SELECT body, rating, novel_id, updated_at FROM review WHERE id = :target";
            case CHAPTER_COMMENT -> comment("chapter_comment", "");
            case PASSAGE_COMMENT -> comment("passage_annotation", ", c.block_index, c.text_hash");
        };
    }

    private static String comment(String table, String extra) {
        return """
                SELECT c.body, c.gif_url, c.is_spoiler, c.chapter_id, c.created_at, c.parent_id, p.body AS parent_body %s
                FROM %s c LEFT JOIN %s p ON p.id = c.parent_id AND p.deleted_at IS NULL AND NOT social_hidden(:viewer, p.user_id)
                WHERE c.id = :target AND c.deleted_at IS NULL
                """.formatted(extra, table, table);
    }
}
