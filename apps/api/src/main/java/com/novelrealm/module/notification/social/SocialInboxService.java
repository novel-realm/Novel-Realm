package com.novelrealm.module.notification.social;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.notification.bell.NotificationErrorKind;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.bell.UnreadCountResponse;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.social.SocialInboxResponse.SocialNoticeResponse;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
public class SocialInboxService {

    private static final String REACHABLE = """
            (e.social OR CASE e.comment_kind
                WHEN 'CHAPTER_COMMENT' THEN EXISTS (SELECT 1 FROM chapter_comment c
                    WHERE c.id = e.comment_id AND c.chapter_id = e.chapter_id AND c.deleted_at IS NULL)
                WHEN 'PASSAGE_COMMENT' THEN EXISTS (SELECT 1 FROM passage_annotation a
                    WHERE a.id = e.comment_id AND a.chapter_id = e.chapter_id AND a.deleted_at IS NULL
                    AND NOT a.is_private AND a.kind = 'COMMENT' AND e.block_index IS NOT NULL)
                ELSE false END)
            """;

    /** The beginning of a reply under a post, cut as the bell cuts a comment. Its reader is the author of the post. */
    private static final String REPLY_EXCERPT = """
            (SELECT CASE WHEN length(r.body) > 200 THEN left(r.body, 199) || '…' ELSE r.body END
                FROM social_reply r WHERE r.id = s.reply_id)
            """;

    private static final String SOURCES = """
            WITH entries AS (
                (SELECT 'bell-' || n.id AS id, n.seq, n.type AS kind, n.is_read, n.updated_at AS created_at,
                       """ + NotificationService.SHOWN_ACTOR + """
                        AS actor_id,
                       n.novel_id, n.chapter_id, n.comment_kind, n.comment_id, n.block_index,
                       CASE WHEN """ + NotificationService.OPEN_EXCERPT + """
                        THEN n.excerpt END AS excerpt, """ + NotificationService.PEOPLE + """
                        AS event_count, NULL::bigint AS post_id, NULL::bigint AS conversation_id,
                       NULL::bigint AS reply_id, NULL::bigint AS message_id, n.reminder, n.id AS row_id, false AS social
                FROM notification n WHERE n.user_id = :viewer
                    AND notification_listed(n.id, n.user_id, n.actor_id, n.type, n.comment_kind, n.comment_id)
                    AND """ + NotificationService.COMMENT_NOT_HIDDEN + """
                    %1$s)
                UNION ALL
                (SELECT 'social-' || id, seq, kind, is_read, created_at,
                       CASE WHEN kind = 'POST_LIKE' THEN
                           (SELECT actor FROM social_like_actors(s) actor ORDER BY actor = s.actor_id DESC, actor LIMIT 1)
                           ELSE actor_id END,
                       NULL, NULL, NULL, NULL, NULL,
                       """ + REPLY_EXCERPT + """
                       , CASE WHEN kind = 'POST_LIKE' THEN (SELECT count(*)::int FROM social_like_actors(s)) ELSE 1 END,
                       post_id, conversation_id, reply_id, message_id, reminder, id, true
                FROM social_notice s WHERE user_id = :viewer AND social_notice_visible(s) %1$s)
            )
            """;
    private static final String ENTRIES = SOURCES.formatted("");
    // No source can contribute more than one page. Apply the cursor and filter before each index scan stops.
    private static final String PAGE = SOURCES.formatted(
            "AND seq < :before AND (NOT :unread OR NOT is_read) ORDER BY seq DESC LIMIT :limit");
    private static final String LATEST = SOURCES.formatted("ORDER BY seq DESC LIMIT 1");
    private static final RowMapper<SocialNoticeResponse> NOTICES =
            new SimplePropertyRowMapper<>(SocialNoticeResponse.class);
    private static final RowMapper<NoticeRow> ROWS = (row, index) -> new NoticeRow(
            Objects.requireNonNull(NOTICES.mapRow(row, index)), row.getBoolean("chapter_open"));

    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final NotificationService bell;
    private final LocatorService locators;

    SocialInboxService(JdbcClient jdbc, UserDirectoryService directory, NotificationService bell, LocatorService locators,
            ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
        this.directory = directory;
        this.bell = bell;
        this.locators = locators;
    }

    private static final String DETAILS = """
                SELECT e.id, e.seq, e.kind, e.is_read AS read, e.created_at,
                    CASE WHEN u.deleted_at IS NULL THEN e.actor_id END AS actor_id, u.deleted_at IS NOT NULL AS actor_deleted,
                    u.pseudo AS actor_pseudo, u.avatar_url AS actor_avatar_url,
                    e.novel_id, n.title AS novel_title, e.chapter_id, c.chapter_number, e.comment_kind, e.comment_id, e.block_index,
                    e.excerpt, e.event_count, NULL AS novel_ref, NULL AS chapter_ref, e.post_id, e.conversation_id,
                    e.reply_id, e.message_id, e.excerpt IS NOT NULL
                        OR spoiler_open(:viewer, e.actor_id, e.chapter_id, true) AS chapter_open
                FROM entries e LEFT JOIN users u ON u.id = e.actor_id LEFT JOIN novels n ON n.id = e.novel_id
                LEFT JOIN chapters c ON c.id = e.chapter_id
            """;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    SocialInboxResponse list(String email, boolean unreadOnly, @Nullable String cursor, int limit) {
        long viewer = directory.requireIdByEmail(email);
        var rows = jdbc.sql(PAGE + DETAILS + " ORDER BY e.seq DESC LIMIT :limit")
                .param("viewer", viewer).param("before", CursorPageResponse.before(cursor)).param("unread", unreadOnly)
                .param("limit", CursorPageResponse.limit(limit) + 1).query(ROWS).list();
        var page = CursorPageResponse.from(rows, limit, Function.identity(), row -> Long.toString(row.notice().seq()));

        return new SocialInboxResponse(locate(page.items()), page.nextCursor(), unreadCount(viewer));
    }

    /** Pushes are hints. The ordered, permission-filtered inbox is the source of every alert. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<SocialNoticeResponse> alerts(String email, long after, int limit) {
        long viewer = directory.requireIdByEmail(email);
        var rows = jdbc.sql(ENTRIES + DETAILS + """
                WHERE e.seq > :after AND NOT e.is_read AND NOT e.reminder AND u.deleted_at IS NULL AND
                """ + REACHABLE + " ORDER BY e.seq LIMIT :limit").param("viewer", viewer).param("after", after).param("limit", CursorPageResponse.limit(limit))
                .query(ROWS).list();

        return locate(rows);
    }

    @Transactional(readOnly = true)
    SocialNoticeResponse target(String email, String key) {
        long viewer = directory.requireIdByEmail(email);
        var row = jdbc.sql(ENTRIES + DETAILS + " WHERE e.social = :social AND e.row_id = :id AND " + REACHABLE)
                .param("viewer", viewer).param("social", social(key)).param("id", number(key))
                .query(ROWS).optional().orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_UNAVAILABLE));

        return locate(List.of(row)).getFirst();
    }

    private List<SocialNoticeResponse> locate(List<NoticeRow> rows) {
        var located = locators.locate(rows, row -> row.notice().novelId(), row -> row.notice().chapterId());

        return rows.stream().map(row -> row.notice().located(located, row.chapterOpen())).toList();
    }

    @Transactional(readOnly = true)
    UnreadCountResponse unread(String email) {
        return new UnreadCountResponse(unreadCount(directory.requireIdByEmail(email)));
    }

    public long unreadCount(long viewer) {
        return jdbc.sql(ENTRIES + "SELECT count(*) FROM entries WHERE NOT is_read").param("viewer", viewer).query(Long.class).single();
    }

    public long latest(long viewer) {
        return jdbc.sql(LATEST + "SELECT coalesce(max(seq), 0) FROM entries").param("viewer", viewer).query(Long.class).single();
    }

    List<String> active(String email, List<String> keys) {
        long viewer = directory.requireIdByEmail(email);
        var ids = keys.stream().map(SocialInboxService::number).toList();

        return jdbc.sql(ENTRIES + """
                SELECT e.id FROM entries e JOIN users u ON u.id = e.actor_id
                WHERE e.row_id IN (:ids) AND e.id IN (:keys) AND NOT e.is_read AND NOT e.reminder AND u.deleted_at IS NULL AND
                """ + REACHABLE).param("viewer", viewer).param("ids", ids).param("keys", keys).query(String.class).list().stream().map(Objects::requireNonNull).toList();
    }

    public boolean eligible(SocialNoticeEvent event) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM social_notice s JOIN users u ON s.actor_id = u.id
                    WHERE s.id = ? AND s.seq = ? AND s.user_id = ? AND NOT s.is_read AND NOT s.reminder
                    AND u.deleted_at IS NULL AND social_notice_visible(s))
                """).params(event.id(), event.seq(), event.recipientId()).query(Boolean.class).single();
    }

    private static boolean social(String key) {
        if (!key.startsWith("social-") && !key.startsWith("bell-")) {
            throw new ApiException(NotificationErrorKind.INVALID_NOTIFICATION_ID);
        }

        return key.startsWith("social-");
    }

    private static long number(String key) {
        return CursorPageResponse.before(key.substring(social(key) ? 7 : 5));
    }

    @Transactional
    void read(String email, String key, boolean read) {
        long viewer = lock(email);
        boolean changed = jdbc.sql((social(key) ? """
                UPDATE social_notice s SET is_read = ?, reminder = ? WHERE id = ? AND user_id = ? AND (? OR social_notice_visible(s))
                """ : """
                UPDATE notification SET is_read = ?, reminder = ? WHERE id = ? AND user_id = ?
                    AND (? OR (notification_listed(id, user_id, actor_id, type, comment_kind, comment_id) AND
                """ + NotificationService.COMMENT_NOT_HIDDEN + "))")
                + " RETURNING (old.is_read, old.reminder) <> (new.is_read, new.reminder)")
                .params(read, !read, number(key), viewer, read).query(Boolean.class).optional()
                .orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_UNAVAILABLE));

        if (changed) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    @Transactional
    void readGroup(String email, List<String> keys) {
        markGroup(email, keys, "is_read = true, reminder = false", "NOT is_read");
    }

    /** Only the lines the bell still lists: another would count in the badge without a line to read. */
    @Transactional
    void unreadGroup(String email, List<String> keys) {
        markGroup(email, keys, "is_read = false, reminder = true", "is_read");
    }

    private void markGroup(String email, List<String> keys, String state, String differs) {
        long viewer = lock(email);
        var groups = keys.stream().collect(Collectors.partitioningBy(SocialInboxService::social,
                Collectors.mapping(SocialInboxService::number, Collectors.toList())));
        int changed = 0;

        for (var entry : groups.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }

            String lines = entry.getKey()
                    ? "UPDATE social_notice n SET %s WHERE user_id = :viewer AND %s AND id IN (:ids) AND social_notice_visible(n)"
                    : "UPDATE notification SET %s WHERE user_id = :viewer AND %s AND id IN (:ids)"
                            + " AND notification_listed(id, user_id, actor_id, type, comment_kind, comment_id) AND "
                            + NotificationService.COMMENT_NOT_HIDDEN;
            changed += jdbc.sql(lines.formatted(state, differs)).param("viewer", viewer).param("ids", entry.getValue()).update();
        }

        if (changed > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    @Transactional
    void readTarget(String email, String kind, long id) {
        long viewer = lock(email);
        int marked = jdbc.sql("""
                UPDATE social_notice s SET is_read = true, reminder = false
                WHERE user_id = :viewer AND NOT is_read AND social_notice_visible(s)
                AND CASE :kind WHEN 'POST' THEN post_id = :id WHEN 'CONVERSATION' THEN conversation_id = :id
                    WHEN 'MEMBER' THEN follow_id IS NOT NULL AND actor_id = :id ELSE false END
                """).param("viewer", viewer).param("kind", kind).param("id", id).update();

        if (marked > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    private long lock(String email) {
        long viewer = directory.requireIdByEmail(email);
        bell.lockForUser(viewer);

        return viewer;
    }

    @Transactional
    void readAll(String email) {
        long viewer = lock(email);
        int marked = bell.markAllReadOf(viewer) + jdbc.sql("""
                UPDATE social_notice s SET is_read = true, reminder = false
                WHERE user_id = ? AND NOT is_read AND social_notice_visible(s)
                """).param(viewer).update();

        if (marked > 0) {
            events.publishEvent(new NotificationReadEvent(viewer));
        }
    }

    /** A notice, and whether its chapter may show its title: once the words show, or once it is read behind a mark. */
    private record NoticeRow(SocialNoticeResponse notice, boolean chapterOpen) {}
}
