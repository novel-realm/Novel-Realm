package com.novelrealm.module.notification.social;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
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
import com.novelrealm.module.notification.social.SocialInboxResponse.SocialNoticeResponse;
import com.novelrealm.module.social.feed.SocialPostResponse.SocialActorResponse;
import com.novelrealm.platform.stream.InboxClient;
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

    private static final String BELL_ROWS = """
                FROM notification n WHERE n.user_id = :viewer
                    AND notification_listed(n.id, n.user_id, n.actor_id, n.type, n.comment_kind, n.comment_id)
                    AND """ + NotificationService.COMMENT_NOT_HIDDEN + """
                    %1$s
            """;
    private static final String SOCIAL_ROWS = """
                FROM social_notice s WHERE user_id = :viewer AND social_notice_visible(s) %2$s %1$s
            """;
    private static final String SEQUENCES = "WITH entries AS ((SELECT seq, is_read " + BELL_ROWS
            + ") UNION ALL (SELECT seq, is_read " + SOCIAL_ROWS + ")) ";
    private static final String SOURCES = """
            WITH entries AS (
                (SELECT 'bell-' || n.id AS id, n.seq, n.type AS kind, n.is_read, n.updated_at AS created_at,
                       """ + NotificationService.PEOPLE + """
                        AS people,
                       n.novel_id, n.chapter_id, n.comment_kind, n.comment_id, n.block_index,
                       CASE WHEN
                       """ + NotificationService.OPEN_EXCERPT + """
                        THEN n.excerpt END AS excerpt, NULL::bigint AS post_id, NULL::bigint AS conversation_id,
                       NULL::bigint AS reply_id, NULL::bigint AS message_id, NULL::bigint AS review_id,
                       n.reminder, n.id AS row_id, false AS social
                """ + BELL_ROWS + """
                )
                UNION ALL
                (SELECT 'social-' || id, seq, kind, is_read, created_at,
                       CASE kind WHEN 'POST_LIKE' THEN
                           ARRAY(SELECT actor FROM social_like_actors(s) actor ORDER BY actor = s.actor_id DESC, actor)
                           WHEN 'POST_COMMENT_REACTION' THEN
                           ARRAY(SELECT actor FROM social_comment_reactors(s) actor ORDER BY actor = s.actor_id DESC, actor)
                           ELSE ARRAY[actor_id] END,
                       (SELECT novel_id FROM review WHERE id = s.review_id), NULL, NULL, NULL, NULL,
                       social_notice_excerpt(s), post_id, conversation_id, reply_id, message_id, review_id, reminder, id, true
                """ + SOCIAL_ROWS + """
                )
            )
            """;
    // No source can contribute more than one page. Apply the cursor and filter before each index scan stops.
    private static final String PAGE = "AND seq < :before AND (NOT :unread OR NOT is_read) ORDER BY seq DESC LIMIT :limit";
    private static final String LATEST = "ORDER BY seq DESC LIMIT 1";
    private static final RowMapper<SocialNoticeResponse> NOTICES =
            new SimplePropertyRowMapper<>(SocialNoticeResponse.class);

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final LocatorService locators;
    private final NotificationService bell;

    SocialInboxService(JdbcClient jdbc, UserDirectoryService directory, LocatorService locators, NotificationService bell) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.locators = locators;
        this.bell = bell;
    }

    private static final String DETAILS = """
                SELECT e.id, e.seq, e.kind, e.is_read AS read, e.created_at,
                    CASE WHEN u.deleted_at IS NULL THEN u.id END AS actor_id, u.deleted_at IS NOT NULL AS actor_deleted,
                    u.pseudo AS actor_pseudo, u.avatar_url AS actor_avatar_url,
                    e.novel_id, n.title AS novel_title, e.chapter_id, c.chapter_number, e.comment_kind, e.comment_id, e.block_index,
                    e.excerpt, cardinality(e.people) AS event_count, NULL AS novel_ref, NULL AS chapter_ref, e.post_id,
                    e.conversation_id, e.reply_id, e.message_id, e.review_id, NULL AS second_actor,
                    other.id AS second_id, other.pseudo AS second_pseudo, other.avatar_url AS second_avatar_url
                FROM entries e LEFT JOIN users u ON u.id = e.people[1]
                LEFT JOIN users other ON other.id = e.people[2] AND cardinality(e.people) = 2
                LEFT JOIN novels n ON n.id = e.novel_id LEFT JOIN chapters c ON c.id = e.chapter_id
            """;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    SocialInboxResponse list(InboxRequest request, boolean unreadOnly, @Nullable String cursor, int limit) {
        long viewer = directory.requireIdByEmail(request.email());
        var rows = jdbc.sql(SOURCES.formatted(PAGE, request.filter()) + DETAILS + " ORDER BY e.seq DESC LIMIT :limit")
                .param("viewer", viewer).param("before", CursorPageResponse.before(cursor)).param("unread", unreadOnly)
                .param("limit", CursorPageResponse.limit(limit) + 1).query(Line::read).list();
        var page = CursorPageResponse.from(rows, limit, Function.identity(), line -> Long.toString(line.notice().seq()));

        return new SocialInboxResponse(locate(page.items()), page.nextCursor(), unreadCount(viewer, request.client()));
    }

    /** Pushes are hints. The ordered, permission-filtered inbox is the source of every alert. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<SocialNoticeResponse> alerts(InboxRequest request, long after, int limit) {
        long viewer = directory.requireIdByEmail(request.email());
        var rows = jdbc.sql(SOURCES.formatted("", request.filter()) + DETAILS + """
                WHERE e.seq > :after AND NOT e.is_read AND NOT e.reminder AND u.deleted_at IS NULL AND
                """ + REACHABLE + " ORDER BY e.seq LIMIT :limit").param("viewer", viewer).param("after", after).param("limit", CursorPageResponse.limit(limit))
                .query(Line::read).list();

        return locate(rows);
    }

    @Transactional(readOnly = true)
    SocialNoticeResponse target(InboxRequest request, String key) {
        long viewer = directory.requireIdByEmail(request.email());
        var row = jdbc.sql(SOURCES.formatted("", request.filter()) + DETAILS + " WHERE e.social = :social AND e.row_id = :id AND " + REACHABLE)
                .param("viewer", viewer).param("social", SocialReceiptService.social(key)).param("id", SocialReceiptService.number(key))
                .query(Line::read).optional().orElseThrow(() -> new ApiException(NotificationErrorKind.NOTIFICATION_UNAVAILABLE));

        return locate(List.of(row)).getFirst();
    }

    private List<SocialNoticeResponse> locate(List<Line> lines) {
        var located = locators.locate(lines, line -> line.notice().novelId(), line -> line.notice().chapterId());

        return lines.stream().map(line -> line.notice().with(located, line.second())).toList();
    }

    @Transactional(readOnly = true)
    UnreadCountResponse unread(InboxRequest request) {
        return new UnreadCountResponse(unreadCount(directory.requireIdByEmail(request.email()), request.client()));
    }

    public long unreadCount(long viewer, InboxClient client) {
        return jdbc.sql(SEQUENCES.formatted("", InboxRequest.filter(client)) + "SELECT count(*) FROM entries WHERE NOT is_read")
                .param("viewer", viewer).query(Long.class).single();
    }

    public long latest(long viewer, InboxClient client) {
        return jdbc.sql(SEQUENCES.formatted(LATEST, InboxRequest.filter(client)) + "SELECT coalesce(max(seq), 0) FROM entries")
                .param("viewer", viewer).query(Long.class).single();
    }

    List<String> active(InboxRequest request, List<String> keys) {
        long viewer = directory.requireIdByEmail(request.email());
        var ids = keys.stream().map(SocialReceiptService::number).toList();

        return jdbc.sql(SOURCES.formatted("", request.filter()) + """
                SELECT e.id FROM entries e JOIN users u ON u.id = e.people[1]
                WHERE e.row_id IN (:ids) AND e.id IN (:keys) AND NOT e.is_read AND NOT e.reminder AND u.deleted_at IS NULL AND
                """ + REACHABLE).param("viewer", viewer).param("ids", ids).param("keys", keys).query(String.class).list().stream().map(Objects::requireNonNull).toList();
    }

    public boolean eligible(SocialNoticeEvent event) {
        return eligibleSequences(List.of(event)).contains(event.seq());
    }

    public Set<Long> eligibleSequences(List<SocialNoticeEvent> notices) {
        return bell.eligibleSocialSequences(notices.stream().map(SocialNoticeEvent::id).toArray(Long[]::new),
                notices.stream().map(SocialNoticeEvent::recipientId).toArray(Long[]::new),
                notices.stream().map(SocialNoticeEvent::seq).toArray(Long[]::new));
    }

    /** The mapper of a record fills no record inside it, so the other person of a line is read beside its notice. */
    private record Line(SocialNoticeResponse notice, @Nullable SocialActorResponse second) {

        static Line read(ResultSet row, int index) throws SQLException {
            var notice = Objects.requireNonNull(NOTICES.mapRow(row, index));
            String pseudo = row.getString("second_pseudo");

            return new Line(notice, pseudo == null ? null
                    : new SocialActorResponse(row.getLong("second_id"), pseudo, row.getString("second_avatar_url"), false));
        }
    }
}
