package com.novelrealm.module.messaging.delivery;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.messaging.delivery.DirectAlertResponse.PreviewResponse;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
public class MessagingPushService {

    public static final String CHANNEL = "direct_messages";

    private static final int PAGE_SIZE = 25;
    private static final int HISTORY_SIZE = 5;
    private static final String VISIBLE = """
            m.sender_id <> r.user_id AND r.state <> 'DECLINED'
            AND greatest(r.read_id, r.alert_after_id) < m.id
            AND m.removed_at IS NULL AND NOT social_blocked(r.user_id, m.sender_id)
            AND NOT EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = r.user_id)
            AND
            """ + MessagingAccessService.heardBy("r");

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;

    MessagingPushService(JdbcClient jdbc, UserDirectoryService directory) {
        this.jdbc = jdbc;
        this.directory = directory;
    }

    /** A bounded history per conversation, including requests. A read or retraction can shrink any history. */
    @Transactional(readOnly = true)
    public CursorPageResponse<DirectAlertResponse> unread(long recipient, long after) {
        var rows = jdbc.sql("""
                SELECT r.conversation_id, sender.id AS sender_id, sender.pseudo, recent.id AS message_id,
                    (extract(epoch FROM recent.created_at) * 1000)::bigint AS sent_at,
                    recent.kind, recent.body, coalesce(s.push_previews, true) AS previews, r.state = 'REQUEST' AS request
                FROM dm_member r
                JOIN users recipient ON recipient.id = r.user_id AND recipient.deleted_at IS NULL
                JOIN dm_conversation c ON c.id = r.conversation_id AND c.kind = 'DIRECT'
                JOIN LATERAL (
                    SELECT m.id, m.sender_id, m.kind, m.body, m.created_at FROM dm_message m
                    WHERE m.conversation_id = r.conversation_id AND
                """ + VISIBLE + """
                    ORDER BY m.id DESC LIMIT :history
                ) recent ON true
                JOIN users sender ON sender.id = recent.sender_id AND sender.deleted_at IS NULL
                LEFT JOIN dm_settings s ON s.user_id = r.user_id
                WHERE r.user_id = :recipient AND r.conversation_id > :after
                ORDER BY r.conversation_id, recent.id LIMIT :batch
                """).param("recipient", recipient).param("after", after).param("history", HISTORY_SIZE)
                .param("batch", PAGE_SIZE * HISTORY_SIZE + 1).query(AlertRow.class).list();
        var groups = new LinkedHashMap<Long, List<AlertRow>>();
        rows.forEach(row -> groups.computeIfAbsent(row.conversationId(), key -> new ArrayList<>()).add(row));

        return CursorPageResponse.from(List.copyOf(groups.values()), PAGE_SIZE,
                group -> group.getFirst().alert(recipient, group), group -> Long.toString(group.getFirst().conversationId()));
    }

    private record AlertRow(long conversationId, long senderId, String pseudo, long messageId, long sentAt, MessageKind kind,
            @Nullable String body, boolean previews, boolean request) {

        DirectAlertResponse alert(long recipient, List<AlertRow> group) {
            return new DirectAlertResponse(recipient, conversationId, senderId, pseudo, group.stream().map(AlertRow::describe).toList());
        }

        PreviewResponse describe() {
            var row = new PushRow(senderId, kind, body, previews, request);

            return new PreviewResponse(messageId, row.previewKind(), row.preview(), sentAt);
        }
    }

    /** Mute or access settings may change between commit and push delivery. Recheck before sending a preview. */
    @Transactional(readOnly = true)
    public Optional<Map<String, String>> payload(DirectPushEvent event) {
        return jdbc.sql("""
                SELECT m.sender_id, m.kind, m.body, coalesce(s.push_previews, true) AS previews, r.state = 'REQUEST' AS request
                FROM dm_message m JOIN dm_member r ON r.conversation_id = m.conversation_id AND r.user_id = :recipient
                JOIN users sender ON sender.id = m.sender_id AND sender.deleted_at IS NULL
                JOIN users recipient ON recipient.id = r.user_id AND recipient.deleted_at IS NULL
                LEFT JOIN dm_settings s ON s.user_id = r.user_id
                WHERE m.id = :message AND m.conversation_id = :conversation AND
                """ + VISIBLE).param("recipient", event.recipientId()).param("message", event.messageId()).param("conversation", event.conversationId())
                .query(PushRow.class).optional().map(row -> Map.of(
                        "payloadType", "DIRECT_MESSAGE", "channel", CHANNEL, "recipientId", Long.toString(event.recipientId()),
                        "conversationId", Long.toString(event.conversationId()), "messageId", Long.toString(event.messageId()),
                        "senderId", Long.toString(row.senderId()), "senderName", directory.requireCard(row.senderId()).pseudo(),
                        "preview", row.preview(), "previewKind", row.previewKind(), "groupKey", "dm:" + event.conversationId()));
    }

    record PushRow(long senderId, MessageKind kind, @Nullable String body, boolean previews, boolean request) {
        private static final ResourceBundle LABELS = ResourceBundle.getBundle("i18n.messaging.push", Locale.ROOT);

        PushRow(long senderId, MessageKind kind, @Nullable String body, boolean previews) {
            this(senderId, kind, body, previews, false);
        }

        String preview() {
            if (request) {
                return LABELS.getString("HIDDEN");
            }

            if (!previews || kind != MessageKind.TEXT) {
                return LABELS.getString(previews ? kind.name() : "HIDDEN");
            }

            String text = body == null ? "" : body.replaceAll("\\s+", " ").strip();
            int end = text.offsetByCodePoints(0, Math.min(120, text.codePointCount(0, text.length())));

            return text.substring(0, end);
        }

        String previewKind() {
            if (request) {
                return "REQUEST";
            }

            if (!previews) {
                return "HIDDEN";
            }

            return kind.name();
        }
    }
}
