package com.novelrealm.module.messaging.history;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.LocatorService;
import com.novelrealm.module.discussion.message.GifUrlValidator.GifAttachment;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.messaging.history.DirectMessageResponse.DeliveryStatus;
import com.novelrealm.module.messaging.history.DirectMessageResponse.ReactionResponse;
import com.novelrealm.module.messaging.history.DirectMessageResponse.ReplyResponse;
import com.novelrealm.module.messaging.share.MessageShareResponse;
import com.novelrealm.module.messaging.share.MessageShareService;
import com.novelrealm.module.messaging.share.MessageShareService.PostShare;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
public class DirectMessageQueryService {

    // Read the quote and its retained mark together. A missing quote from before retention has an unknown mark.
    private static final String VISIBLE = """
            FROM dm_message m JOIN dm_conversation c ON c.id = m.conversation_id AND c.kind = 'DIRECT'
            JOIN dm_member mine ON mine.conversation_id = m.conversation_id AND mine.user_id = :viewer
            JOIN dm_member peer ON peer.conversation_id = m.conversation_id AND peer.user_id <> mine.user_id
            LEFT JOIN dm_settings settings ON settings.user_id = peer.user_id
            LEFT JOIN dm_settings own_settings ON own_settings.user_id = :viewer
            LEFT JOIN passage_annotation q ON q.id = m.quote_id AND q.kind = 'QUOTE'
            CROSS JOIN LATERAL (
                SELECT coalesce(q.is_spoiler, m.quote_spoiler, m.quote_id IS NOT NULL) AS marked
            ) mark
            LEFT JOIN dm_message reply ON reply.id = m.reply_to_id AND NOT EXISTS
                (SELECT 1 FROM dm_hidden h WHERE h.message_id = reply.id AND h.user_id = :viewer)
            WHERE
            """ + MessagingAccessService.readableBy("mine", "peer") + """
                 AND NOT EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = :viewer)
            """;

    private static final String SELECT = """
            SELECT m.*, reply.id AS reply_id, reply.kind AS reply_kind, reply.sender_id AS reply_sender,
                CASE WHEN reply.removed_at IS NULL THEN left(reply.body, 160) END AS reply_excerpt, reply.removed_at IS NOT NULL AS reply_removed,
                mark.marked AS share_marked,
                CASE WHEN m.chapter_id IS NOT NULL THEN NOT spoiler_open(:viewer, m.sender_id, m.chapter_id, mark.marked)
                    ELSE false END AS share_hidden,
                CASE WHEN m.sender_id = :viewer THEN CASE
                    WHEN peer.state <> 'ACTIVE' OR mine.state <> 'ACTIVE' THEN 'SENT'
                    WHEN peer.seen_id >= m.id AND coalesce(settings.read_receipts, true)
                        AND coalesce(own_settings.read_receipts, true) THEN 'SEEN'
                    WHEN peer.delivered_id >= m.id THEN 'DELIVERED' ELSE 'SENT' END END AS delivery
            """;

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final MessagingAccessService access;
    private final MessageShareService shares;
    private final LocatorService locators;

    DirectMessageQueryService(JdbcClient jdbc, UserDirectoryService directory, MessagingAccessService access, MessageShareService shares,
            LocatorService locators) {
        this.jdbc = jdbc;
        this.directory = directory;
        this.access = access;
        this.shares = shares;
        this.locators = locators;
    }

    public DirectMessageResponse one(long viewer, long conversation, long id, boolean reveal) {
        var row = jdbc.sql(SELECT + VISIBLE + " AND m.id = :id AND m.conversation_id = :conversation")
                .param("viewer", viewer).param("id", id).param("conversation", conversation).query(DirectMessageQueryService::row)
                .optional().orElseThrow(MessagingAccessService::unavailable);

        return render(viewer, List.of(row), reveal).getFirst();
    }

    public Map<Long, DirectMessageResponse> byIds(long viewer, List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }

        var rows = jdbc.sql(SELECT + VISIBLE + " AND m.id IN (:ids)").param("viewer", viewer).param("ids", ids)
                .query(DirectMessageQueryService::row).list();

        return render(viewer, rows, false).stream().collect(Collectors.toMap(DirectMessageResponse::id, Function.identity()));
    }

    public DirectMessagePageResponse page(long viewer, long conversation, @Nullable Long before, @Nullable Long after, int limit) {
        access.require(viewer, conversation);
        CursorPageResponse.limit(limit);

        if ((before != null && after != null) || (before != null && before <= 0) || (after != null && after <= 0)) {
            throw MessagingAccessService.invalid(MessagingErrorKind.INVALID_MESSAGE_CURSOR);
        }

        String order = after == null ? " AND m.id < :cursor ORDER BY m.id DESC" : " AND m.id > :cursor ORDER BY m.id";
        long cursor = after == null ? (before == null ? Long.MAX_VALUE : before) : after;
        var rows = jdbc.sql(SELECT + VISIBLE + " AND m.conversation_id = :conversation" + order + " LIMIT :limit")
                .param("viewer", viewer).param("conversation", conversation).param("cursor", cursor).param("limit", limit + 1)
                .query(DirectMessageQueryService::row).list();
        var slice = rows.subList(0, Math.min(limit, rows.size()));
        var items = render(viewer, after == null ? slice.reversed() : slice, false);
        Long older = !items.isEmpty() && (after != null || rows.size() > limit) ? items.getFirst().id() : null;
        Long newer = !items.isEmpty() && (after == null || rows.size() > limit) ? items.getLast().id() : null;

        return new DirectMessagePageResponse(items, older, newer);
    }

    private List<DirectMessageResponse> render(long viewer, List<Row> rows, boolean reveal) {
        if (rows.isEmpty()) {
            return List.of();
        }

        var ids = rows.stream().map(Row::id).toList();
        var mentions = mentions(viewer, ids);
        var reactions = new HashMap<Long, List<ReactionResponse>>();
        jdbc.sql("""
                SELECT r.message_id, r.user_id, r.emoji FROM dm_reaction r JOIN dm_message m ON m.id = r.message_id
                WHERE m.id IN (:ids) AND m.removed_at IS NULL ORDER BY r.user_id
                """)
                .param("ids", ids).query((r, i) -> {
                    reactions.computeIfAbsent(r.getLong(1), key -> new ArrayList<>()).add(new ReactionResponse(r.getLong(2), r.getString(3)));
                    return r.getLong(1);
                }).list();

        var posts = shares.posts(viewer, rows.stream().filter(m -> m.post() != null)
                .map(m -> new PostShare(m.id(), m.post(), reveal || viewer == m.sender())).toList());
        LocatorProjection located = locators.locate(rows.stream().map(Row::share).filter(Objects::nonNull).toList(),
                MessageShareResponse::novelId, MessageShareResponse::chapterId);

        return rows.stream().map(m -> {
            boolean mine = viewer == m.sender();

            return new DirectMessageResponse(m.id(), m.conversation(), m.sender(), mine ? m.client() : null, m.kind(),
                    m.text(), m.gif().url(), m.gif().previewUrl(), GifAttachment.favoriteKey(m.gif().url(), m.gif().id()),
                    m.gif().width(), m.gif().height(), m.share() == null ? null : m.share().located(located, reveal), posts.get(m.id()), m.reply(),
                    mentions.getOrDefault(m.id(), List.of()),
                    reactions.getOrDefault(m.id(), List.of()), m.created(), m.edited(), m.removed(), m.status());
        }).toList();
    }

    private Map<Long, List<DirectMentionResponse>> mentions(long viewer, Collection<Long> ids) {
        record Mention(long messageId, long userId, String handle) {}
        var rows = jdbc.sql("""
                SELECT n.message_id, n.user_id, n.handle FROM dm_mention n JOIN dm_message m ON m.id = n.message_id
                WHERE m.id IN (:ids) AND m.removed_at IS NULL ORDER BY n.user_id
                """)
                .param("ids", ids).query((r, i) -> new Mention(r.getLong(1), r.getLong(2), r.getString(3))).list();
        var visible = directory.directMentionCards(rows.stream().map(Mention::userId).distinct().toList(), viewer, false);
        var mentions = new HashMap<Long, List<DirectMentionResponse>>();

        for (var entry : rows) {
            var card = visible.get(entry.userId());

            if (card != null) {
                mentions.computeIfAbsent(entry.messageId(), key -> new ArrayList<>())
                        .add(DirectMentionResponse.from(card, entry.handle()));
            }
        }

        return mentions;
    }

    private static Row row(ResultSet r, int index) throws SQLException {
        var novel = r.getObject("novel_id", Long.class);
        var share = novel == null ? null : new MessageShareResponse(novel, r.getString("novel_title"), r.getString("cover_url"),
                r.getObject("chapter_id", Long.class), r.getObject("chapter_number", Integer.class), r.getObject("quote_id", Long.class),
                r.getObject("block_index", Integer.class), r.getString("quote_text"), r.getBoolean("share_hidden"),
                r.getBoolean("share_marked"), null, null);
        var replyId = r.getObject("reply_id", Long.class);
        var reply = replyId == null ? null : new ReplyResponse(replyId, r.getLong("reply_sender"), MessageKind.valueOf(r.getString("reply_kind")),
                r.getString("reply_excerpt"), r.getBoolean("reply_removed"));
        var status = r.getString("delivery");
        Timestamp edited = r.getTimestamp("edited_at");

        return new Row(r.getLong("id"), r.getLong("conversation_id"), r.getLong("sender_id"), r.getObject("client_id", UUID.class),
                MessageKind.valueOf(r.getString("kind")), r.getString("body"), gifOf(r), share,
                r.getObject("post_id", Long.class), reply,
                r.getTimestamp("created_at").toInstant(), edited == null ? null : edited.toInstant(), r.getTimestamp("removed_at") != null,
                status == null ? null : DeliveryStatus.valueOf(status)).readable();
    }

    private static StoredGif gifOf(ResultSet r) throws SQLException {
        return new StoredGif(r.getString("gif_url"), r.getString("gif_preview_url"), r.getString("gif_id"),
                r.getObject("gif_width", Integer.class), r.getObject("gif_height", Integer.class));
    }

    /** The columns of a GIF as stored, all null on a message without one; an older GIF has its URL alone. */
    private record StoredGif(@Nullable String url, @Nullable String previewUrl, @Nullable String id,
            @Nullable Integer width, @Nullable Integer height) {

        static final StoredGif NONE = new StoredGif(null, null, null, null, null);
    }

    private record Row(long id, long conversation, long sender, UUID client, MessageKind kind, @Nullable String text,
            StoredGif gif, @Nullable MessageShareResponse share, @Nullable Long post, @Nullable ReplyResponse reply, Instant created,
            @Nullable Instant edited, boolean removed, @Nullable DeliveryStatus status) {

        /** What the team removes keeps its content for it to bring back: its readers find what a withdrawal leaves. */
        Row readable() {
            return removed ? new Row(id, conversation, sender, client, kind, null, StoredGif.NONE, null, null, null, created,
                    null, true, status) : this;
        }
    }
}
