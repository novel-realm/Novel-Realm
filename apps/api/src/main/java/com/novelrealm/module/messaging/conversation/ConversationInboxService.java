package com.novelrealm.module.messaging.conversation;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SimplePropertyRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.UserCardProjection;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.conversation.DirectConversationResponse.ConversationStatus;
import com.novelrealm.module.messaging.history.DirectMessageQueryService;
import com.novelrealm.module.messaging.history.DirectMessageResponse;
import com.novelrealm.module.messaging.projection.DirectMemberResponse;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
public class ConversationInboxService {

    private static final String PARTICIPANTS = """
            FROM dm_member m JOIN dm_conversation c ON c.id = m.conversation_id AND c.kind = 'DIRECT'
            JOIN dm_member p ON p.conversation_id = c.id AND p.user_id <> m.user_id
            """;
    private static final String VISIBLE = " WHERE m.user_id = :viewer AND " + MessagingAccessService.readableBy("m", "p");
    private static final String UNREAD_MESSAGES = """
            FROM dm_message u WHERE u.conversation_id = c.id AND u.sender_id <> m.user_id
                AND u.id > m.read_id AND u.removed_at IS NULL AND NOT
            """ + MessagingAccessService.hiddenFrom("u", "m.user_id");
    private static final String UNREAD = "SELECT count(*) " + UNREAD_MESSAGES;
    private static final String ROWS = """
            SELECT c.id, p.user_id AS peer, m.muted, m.pinned, m.archived, coalesce(last.id, 0) AS activity,
                CASE WHEN c.first_sender IS NULL THEN 'DRAFT' WHEN m.state = 'REQUEST' THEN 'INCOMING_REQUEST'
                    WHEN p.state <> 'ACTIVE' THEN 'OUTGOING_REQUEST' ELSE 'ACTIVE' END AS status,
            """ + MessagingAccessService.closedTo("m", "p") + " AS closed, (" + UNREAD + ") AS unread " + PARTICIPANTS + """
            LEFT JOIN LATERAL (SELECT msg.id FROM dm_message msg WHERE msg.conversation_id = c.id AND NOT
            """ + MessagingAccessService.hiddenFrom("msg", "m.user_id") + """
                 ORDER BY msg.id DESC LIMIT 1) last ON true
            """ + VISIBLE;

    private static final RowMapper<InboxRow> INBOX_ROWS = new SimplePropertyRowMapper<>(InboxRow.class);

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final DirectMessageQueryService messages;

    ConversationInboxService(JdbcClient jdbc, UserDirectoryService directory, DirectMessageQueryService messages) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.messages = messages;
    }

    public record UnreadResponse(long unreadCount, long requestUnreadCount, long unreadConversationCount,
            long requestCount, long archivedCount) {}

    public UnreadResponse unread(long viewer) {
        return jdbc.sql("""
                SELECT coalesce(sum(n), 0) AS unread_count,
                    coalesce(sum(n) FILTER (WHERE state = 'REQUEST'), 0) AS request_unread_count,
                    count(*) FILTER (WHERE heard AND n > 0) AS unread_conversation_count,
                    count(*) FILTER (WHERE state = 'REQUEST' AND started AND shown) AS request_count,
                    count(*) FILTER (WHERE state = 'ACTIVE' AND archived AND shown) AS archived_count
                """ + " FROM (SELECT m.state, m.archived, " + MessagingAccessService.heardBy("m") + " AS heard, c.first_sender IS NOT NULL AS started, EXISTS ("
                + "SELECT 1 FROM dm_message v WHERE v.conversation_id = c.id AND NOT "
                + MessagingAccessService.hiddenFrom("v", "m.user_id") + ") AS shown, ("
                + UNREAD + ") AS n " + PARTICIPANTS + VISIBLE + ") counts")
                .param("viewer", viewer).query(UnreadResponse.class).single();
    }

    public DirectConversationResponse one(long viewer, long conversation) {
        var row = jdbc.sql(ROWS + " AND c.id = :id").param("viewer", viewer).param("id", conversation)
                .query(INBOX_ROWS).optional().orElseThrow(MessagingAccessService::unavailable);

        return response(row, directory.requireCard(row.peer()), messages.previews(viewer, row.activity() == 0 ? List.of() : List.of(row.activity())));
    }

    public CursorPageResponse<DirectConversationResponse> list(long viewer, String filter, String query, @Nullable String cursor, int limit) {
        CursorPageResponse.limit(limit);
        String folder = switch (filter) {
            case "inbox" -> "m.state = 'ACTIVE' AND NOT m.archived";
            case "unread" -> "m.state = 'ACTIVE' AND NOT m.archived AND EXISTS (SELECT 1 " + UNREAD_MESSAGES + " OFFSET 0)";
            case "requests" -> "m.state = 'REQUEST'";
            case "archived" -> "m.state = 'ACTIVE' AND m.archived";
            default -> throw MessagingAccessService.invalid(MessagingErrorKind.UNKNOWN_INBOX);
        };

        Cursor boundary = Cursor.parse(cursor);
        // Only matching messages need the live spoiler and attachment checks.
        var rows = jdbc.sql(ROWS + " AND c.first_sender IS NOT NULL AND last.id IS NOT NULL AND " + folder + """
                 AND (:query = '' OR (SELECT strpos(search_fold(u.pseudo), search_fold(:query)) > 0 FROM users u WHERE u.id = p.user_id)
                     OR EXISTS (SELECT 1 FROM dm_message msg WHERE msg.conversation_id = c.id
                         AND msg.removed_at IS NULL AND msg.body IS NOT NULL AND NOT
                """ + MessagingAccessService.hiddenFrom("msg", "m.user_id") + """
                         AND CASE WHEN strpos(search_fold(msg.body), (SELECT search_fold(:query))) > 0
                             THEN dm_preview_open(m.user_id, msg) ELSE false END))
                 AND (m.pinned, coalesce(last.id, 0), c.id) < (:pin, :activity, :id)
                 ORDER BY m.pinned DESC, coalesce(last.id, 0) DESC, c.id DESC LIMIT :limit
                """).param("viewer", viewer).param("query", query.strip()).param("pin", boundary.pinned())
                .param("activity", boundary.activity()).param("id", boundary.id()).param("limit", limit + 1)
                .query(INBOX_ROWS).list();
        var members = directory.cardsByIds(rows.stream().map(InboxRow::peer).toList());
        var last = messages.previews(viewer, rows.stream().limit(limit).map(InboxRow::activity).toList());

        return CursorPageResponse.from(rows, limit,
                row -> response(row, Objects.requireNonNull(members.get(row.peer())), last), row -> row.cursor().encoded());
    }

    private static DirectConversationResponse response(InboxRow row, UserCardProjection member, Map<Long, DirectMessageResponse> last) {
        // A blocked viewer must not see the pictures the peer chooses afterwards.
        String avatar = row.closed() ? null : member.avatarUrl();
        var peer = new DirectMemberResponse(member.id(), member.pseudo(), avatar, member.deleted());

        return new DirectConversationResponse(row.id(), peer, row.status(), row.muted(), row.pinned(), row.archived(), row.closed(), row.unread(),
                last.get(row.activity()));
    }

    private record InboxRow(long id, long peer, boolean muted, boolean pinned, boolean archived, long activity,
            ConversationStatus status, boolean closed, long unread) {
        Cursor cursor() {
            return new Cursor(pinned, activity, id);
        }
    }

    private record Cursor(boolean pinned, long activity, long id) {
        String encoded() {
            return (pinned ? "1" : "0") + "." + activity + "." + id;
        }

        static Cursor parse(@Nullable String value) {
            if (value == null) {
                return new Cursor(true, Long.MAX_VALUE, Long.MAX_VALUE);
            }

            try {
                String[] parts = value.split("[.]", -1);

                if (parts.length == 3 && (parts[0].equals("0") || parts[0].equals("1"))) {
                    var cursor = new Cursor(parts[0].equals("1"), Long.parseLong(parts[1]), Long.parseLong(parts[2]));

                    if (cursor.activity() >= 0 && cursor.id() > 0) {
                        return cursor;
                    }
                }
            } catch (NumberFormatException ignored) {
                // A malformed cursor is refused below, as an out-of-range one.
            }

            throw MessagingAccessService.invalid(MessagingErrorKind.INVALID_CONVERSATION_CURSOR);
        }
    }
}
