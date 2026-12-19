package com.novelrealm.module.social.membercomments;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.membercomments.MemberCommentResponse.MemberCommentKind;
import com.novelrealm.platform.web.CursorPageResponse;

/**
 * The comments of a member under chapters and on passages, merged by date in one query. A comment passes the spoiler
 * gate of the database, {@code spoiler_open}, or a reveal opens it on demand.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class MemberCommentsService {

    private static final String COMMENTS = """
            SELECT m.kind, m.id, m.chapter_id, m.block_index, m.text_hash, m.prev_hash, m.next_hash, m.excerpt,
                m.reply, m.edited, m.created_at,
                ch.chapter_number, ch.title AS chapter_title, n.id AS novel_id, n.title AS novel_title, n.cover_image_url,
                gate.open, m.is_spoiler, CASE WHEN gate.open THEN m.body END AS body, CASE WHEN gate.open THEN m.gif_url END AS gif_url,
                CASE WHEN gate.open THEN m.gif_preview_url END AS gif_preview_url,
                (SELECT count(*) FROM comment_vote v WHERE v.source_kind = m.source_kind AND v.source_id = m.id
                    AND v.value = 1 AND NOT social_hidden(:viewer, v.user_id)) AS likes,
                CASE m.kind
                    WHEN 'CHAPTER' THEN (SELECT count(*) FROM chapter_comment r WHERE r.parent_id = m.id
                        AND r.deleted_at IS NULL AND NOT social_hidden(:viewer, r.user_id))
                    ELSE (SELECT count(*) FROM passage_annotation r WHERE r.parent_id = m.id AND r.kind = 'COMMENT'
                        AND r.deleted_at IS NULL AND NOT social_hidden(:viewer, r.user_id)) END AS reply_count
            FROM (
                SELECT 'CHAPTER' AS kind, 'CHAPTER_COMMENT' AS source_kind, c.id, c.chapter_id, NULL::int AS block_index,
                    NULL::varchar AS text_hash, NULL::varchar AS prev_hash, NULL::varchar AS next_hash,
                    NULL::varchar AS excerpt, c.body, c.gif_url, c.gif_preview_url, c.parent_id IS NOT NULL AS reply,
                    c.updated_at > c.created_at + interval '1 second' AS edited, c.is_spoiler, c.created_at
                FROM chapter_comment c WHERE c.user_id = :member AND c.deleted_at IS NULL
                UNION ALL
                SELECT 'PASSAGE', 'PASSAGE_COMMENT', a.id, a.chapter_id, a.block_index, a.text_hash, a.prev_hash,
                    a.next_hash, a.excerpt, a.body, a.gif_url, a.gif_preview_url, a.parent_id IS NOT NULL, false,
                    a.is_spoiler, a.created_at
                FROM passage_annotation a WHERE a.user_id = :member AND a.kind = 'COMMENT' AND NOT a.is_private
                    AND a.deleted_at IS NULL
            ) m
            JOIN chapters ch ON ch.id = m.chapter_id JOIN novels n ON n.id = ch.novel_id
            CROSS JOIN LATERAL (SELECT (:reveal OR spoiler_open(:viewer, :member, m.chapter_id, m.is_spoiler)) AS open) gate
            """;

    private final JdbcClient jdbc;
    private final SocialAccessService access;
    private final MemberCommentPlaceService places;

    MemberCommentsService(JdbcClient jdbc, SocialAccessService access, MemberCommentPlaceService places) {
        this.jdbc = jdbc;
        this.access = access;
        this.places = places;
    }

    CursorPageResponse<MemberCommentResponse> page(String email, MemberCommentsRequest request) {
        long viewer = viewer(email, request.member(), request.preview());
        var after = MemberCommentCursorRequest.parse(request.cursor());
        var rows = jdbc.sql(COMMENTS + """
                WHERE (cast(:time AS timestamp) IS NULL OR (m.created_at, m.kind, m.id) < (:time, :kind, :id))
                ORDER BY m.created_at DESC, m.kind DESC, m.id DESC LIMIT :limit
                """).param("member", request.member()).param("viewer", viewer).param("reveal", false)
                .param("time", after.time() == null ? null : LocalDateTime.ofInstant(after.time(), ZoneOffset.UTC))
                .param("kind", after.kind()).param("id", after.id())
                .param("limit", CursorPageResponse.limit(request.limit()) + 1)
                .query(MemberCommentsService::read).list();

        return CursorPageResponse.from(places.describe(rows), request.limit(), Function.identity(),
                MemberCommentCursorRequest::after);
    }

    MemberCommentResponse reveal(String email, long member, MemberCommentKind kind, long comment) {
        long viewer = viewer(email, member, false);
        var rows = jdbc.sql(COMMENTS + " WHERE m.kind = :kind AND m.id = :comment")
                .param("member", member).param("viewer", viewer).param("reveal", true)
                .param("kind", kind.name()).param("comment", comment)
                .query(MemberCommentsService::read).list();

        return places.describe(rows).stream().findFirst().orElseThrow(SocialAccessService::unavailable);
    }

    /** Who reads: the caller, or nobody in particular for the preview of one's own profile as members see it. */
    private long viewer(String email, long member, boolean preview) {
        long caller = access.viewer(email);

        if (preview && caller != member) {
            throw SocialAccessService.unavailable();
        }

        long viewer = preview ? 0 : caller;

        if (viewer != member && !shown(viewer, member)) {
            throw SocialAccessService.unavailable();
        }

        return viewer;
    }

    private boolean shown(long viewer, long member) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM users u JOIN social_preference p ON p.user_id = u.id
                    WHERE u.id = :member AND u.deleted_at IS NULL AND p.show_comments AND social_can_visit(:viewer, u.id))
                """).param("member", member).param("viewer", viewer).query(Boolean.class).single();
    }

    private static MemberCommentRow read(ResultSet row, int index) throws SQLException {
        return new MemberCommentRow(MemberCommentKind.valueOf(row.getString("kind")), row.getLong("id"),
                new MemberCommentRow.Place(row.getLong("novel_id"), row.getString("novel_title"),
                        row.getString("cover_image_url"), row.getLong("chapter_id"), row.getInt("chapter_number"),
                        row.getString("chapter_title")),
                new MemberCommentRow.Anchor(row.getObject("block_index", Integer.class), row.getString("text_hash"),
                        row.getString("prev_hash"), row.getString("next_hash"), row.getString("excerpt")),
                row.getBoolean("open") ? new MemberCommentRow.Content(row.getString("body"), row.getString("gif_url"),
                        row.getString("gif_preview_url")) : null,
                new MemberCommentRow.Standing(row.getBoolean("reply"), row.getBoolean("edited"), row.getLong("likes"),
                        row.getLong("reply_count"), row.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        row.getBoolean("is_spoiler")));
    }

    /** One comment as the query reads it, before its passage is quoted and its mentions attached. */
    record MemberCommentRow(MemberCommentKind kind, long id, Place place, Anchor anchor, @Nullable Content content,
            Standing standing) {

        record Place(long novelId, String novelTitle, @Nullable String coverUrl, long chapterId, int chapterNumber,
                String chapterTitle) {}

        /** The anchor of a passage comment as stored, with the start of its block when it was kept. */
        record Anchor(@Nullable Integer storedIndex, @Nullable String hash, @Nullable String prevHash,
                @Nullable String nextHash, @Nullable String excerpt) {}

        record Content(@Nullable String body, @Nullable String gifUrl, @Nullable String gifPreviewUrl) {}

        record Standing(boolean reply, boolean edited, long likes, long replyCount, Instant createdAt, boolean spoiler) {}
    }
}
