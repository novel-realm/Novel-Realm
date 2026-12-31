package com.novelrealm.module.social.conversation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.comment.ChapterCommentPageResponse;
import com.novelrealm.module.discussion.comment.ChapterCommentResponse;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.discussion.thread.ChapterCommentResponseService;
import com.novelrealm.module.discussion.thread.ThreadMessageProjection;
import com.novelrealm.module.discussion.thread.ThreadPageRequest;
import com.novelrealm.module.social.access.SocialAccessService;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Place;
import com.novelrealm.module.social.conversation.PostCommentAccessService.Reader;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class PostThreadService {

    // Rank only ids. The same rank locates a reply even when its root has turned into a tombstone.
    private static final String THREADS = """
            WITH visible AS MATERIALIZED (SELECT * FROM social_discussion(:viewer, :post)),
            totals AS (
                SELECT coalesce(parent_id, id) AS root, count(*) AS live, count(parent_id) AS replies
                FROM visible GROUP BY coalesce(parent_id, id)),
            ranked AS MATERIALIZED (
                SELECT t.root, t.live, row_number() OVER (ORDER BY
                    CASE WHEN :discussed THEN t.replies END DESC, r.published_at DESC, t.root DESC) - 1 AS position
                FROM totals t JOIN social_reply r ON r.id = t.root WHERE r.post_id = :post AND r.parent_id IS NULL)
            """;
    private static final String PAGE = THREADS + """
            , selected AS (
                SELECT * FROM ranked WHERE position >= :start AND position < :end),
            messages AS (
                SELECT root AS id, position FROM selected
                UNION ALL SELECT v.id, s.position FROM visible v JOIN selected s ON s.root = v.parent_id),
            counts AS (SELECT count(*) AS threads, coalesce(sum(live), 0) AS total FROM ranked)
            SELECT c.*, r.* FROM counts c LEFT JOIN messages m ON true LEFT JOIN social_reply r ON r.id = m.id
            ORDER BY m.position, r.parent_id NULLS FIRST, r.published_at, r.id
            """;
    private static final String LOCATION = THREADS + """
            SELECT r.*, s.position, s.root, comment_marked('POST_COMMENT', r.id) AS marked
            FROM visible v JOIN ranked s ON s.root = coalesce(v.parent_id, v.id)
            JOIN social_reply r ON r.id = v.id WHERE v.id = :id
            """;

    private final JdbcClient jdbc;
    private final PostCommentAccessService access;
    private final UserDirectoryService directory;
    private final ChapterCommentResponseService responses;

    PostThreadService(JdbcClient jdbc, PostCommentAccessService access, UserDirectoryService directory,
            ChapterCommentResponseService responses) {
        this.jdbc = jdbc;
        this.access = access;
        this.directory = directory;
        this.responses = responses;
    }

    ChapterCommentPageResponse list(Reader reader, long post, ThreadPageRequest request) {
        var place = access.open(reader, post, false);
        var page = request.bounded();
        var rows = jdbc.sql(PAGE).param("viewer", place.viewer()).param("post", post)
                .param("discussed", request.discussed()).param("start", page.getOffset())
                .param("end", page.getOffset() + page.getPageSize()).query((row, index) -> new Row(
                        row.getLong("threads"), row.getLong("total"), row.getObject("parent_id", Long.class),
                        row.getObject("id") == null ? null : message(row))).list();

        return page(place, page, rows);
    }

    private ChapterCommentPageResponse page(Place place, PageRequest page, List<Row> rows) {
        List<ThreadMessageProjection> roots = new ArrayList<>();
        Map<Long, List<ThreadMessageProjection>> replies = new HashMap<>();

        for (var row : rows) {
            if (row.message() == null) {
                continue;
            }

            if (row.parent() == null) {
                roots.add(row.message());
            } else {
                replies.computeIfAbsent(row.parent(), id -> new ArrayList<>()).add(row.message());
            }
        }

        var threads = responses.render(roots, replies, reader(place));
        Row counts = rows.getFirst();

        return ChapterCommentPageResponse.from(new PageImpl<>(threads, page, counts.threads()),
                page.getPageNumber() == 0 ? counts.total() : null);
    }

    PostCommentLocationResponse locate(Reader reader, long id, ThreadPageRequest request) {
        var place = access.open(reader, access.postOf(id), false);
        int size = request.bounded().getPageSize();
        var found = jdbc.sql(LOCATION).param("viewer", place.viewer()).param("post", place.post())
                .param("discussed", request.discussed()).param("id", id)
                .query((row, index) -> new Located(row.getLong("root"), row.getInt("position"), message(row, row.getBoolean("marked"))))
                .optional().orElseThrow(SocialAccessService::unavailable);

        return new PostCommentLocationResponse(place.post(), found.root(), found.position() / size, size, single(place, found.message()));
    }

    ChapterCommentResponse written(Place place, long id, boolean edited) {
        var message = jdbc.sql("""
                SELECT r.* FROM social_reply r WHERE id = :id AND post_id = :post AND author_id = :viewer
                    AND social_reply_visible(:viewer, r, true) AND NOT comment_reported(:viewer, 'POST_COMMENT', r.id)
                """).param("viewer", place.viewer()).param("post", place.post()).param("id", id)
                .query((row, index) -> message(row)).optional().orElseThrow(() -> new ApiException(ErrorKind.Platform.RESOURCE_GONE));

        if (!edited) {
            return single(place, message);
        }

        var replies = jdbc.sql("""
                SELECT r.* FROM social_discussion(:viewer, :post) d JOIN social_reply r ON r.id = d.id
                WHERE d.parent_id = :id ORDER BY d.published_at, d.id
                """).param("viewer", place.viewer()).param("post", place.post()).param("id", id)
                .query((row, index) -> message(row)).list();

        return responses.render(List.of(message), Map.of(id, replies), reader(place)).getFirst();
    }

    private ChapterCommentResponse single(Place place, ThreadMessageProjection message) {
        return responses.render(List.of(message), Map.of(), reader(place)).getFirst();
    }

    private ChapterCommentResponseService.Reader reader(Place place) {
        return new ChapterCommentResponseService.Reader(SourceKind.POST_COMMENT, place.viewer(),
                directory.hiddenFrom(place.viewer()), place.removesOthers());
    }

    private static ThreadMessageProjection message(ResultSet row) throws SQLException {
        return message(row, row.getBoolean("spoiler"));
    }

    private static ThreadMessageProjection message(ResultSet row, boolean marked) throws SQLException {
        var edited = row.getTimestamp("edited_at");
        var created = row.getTimestamp("published_at");

        return new ThreadMessageProjection(row.getLong("id"), row.getLong("author_id"), row.getString("body"),
                row.getTimestamp("deleted_at") != null, edited != null, created.toInstant(),
                Objects.requireNonNullElse(edited, created).toInstant(), marked,
                row.getString("gif_url"), row.getString("gif_preview_url"), row.getString("gif_id"),
                row.getObject("gif_width", Integer.class), row.getObject("gif_height", Integer.class));
    }

    private record Row(long threads, long total, @Nullable Long parent, @Nullable ThreadMessageProjection message) {}
    private record Located(long root, int position, ThreadMessageProjection message) {}
}
