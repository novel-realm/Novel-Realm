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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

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
import com.novelrealm.module.messaging.share.MessageShareProjection;
import com.novelrealm.module.messaging.share.MessageShareService;
import com.novelrealm.module.messaging.share.MessageShareService.PostShare;
import com.novelrealm.module.messaging.share.MessageShareService.Snapshot;
import com.novelrealm.module.passage.anchor.QuoteAnchorResponse;
import com.novelrealm.module.passage.quotecard.print.QuoteCardProjection;
import com.novelrealm.platform.stream.InboxClient;
import com.novelrealm.platform.web.CursorPageResponse;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DirectMessageQueryService {

    private enum View { HISTORY, REVEAL, MAILBOX }

    private static final String VISIBLE = """
            FROM dm_message m JOIN dm_conversation c ON c.id = m.conversation_id AND c.kind = 'DIRECT'
            JOIN dm_member mine ON mine.conversation_id = m.conversation_id AND mine.user_id = :viewer
            JOIN dm_member peer ON peer.conversation_id = m.conversation_id AND peer.user_id <> mine.user_id
            LEFT JOIN dm_settings settings ON settings.user_id = peer.user_id
            LEFT JOIN dm_settings own_settings ON own_settings.user_id = :viewer
            LEFT JOIN quote_print shared ON shared.id = m.print_id
            LEFT JOIN quote_print q ON q.id = shared.id AND NOT social_blocked(:viewer, m.sender_id)
            LEFT JOIN dm_message reply ON reply.id = m.reply_to_id AND NOT
            """ + MessagingAccessService.hiddenFrom("reply", ":viewer") + " WHERE " + MessagingAccessService.readableBy("mine", "peer")
            + " AND NOT " + MessagingAccessService.hiddenFrom("m", ":viewer") + "\n";

    private static final String SELECT = """
            SELECT m.*, reply.id AS reply_id, reply.kind AS reply_kind, reply.sender_id AS reply_sender,
                left(reply.body, 160) AS reply_excerpt,
                reply.removed_at IS NOT NULL AS reply_removed,
                reply.id IS NOT NULL AND reply.removed_at IS NULL AND NOT dm_preview_open(:viewer, reply) AS reply_hidden,
                shared.chapter_title, shared.novel_author, shared.source_number,
                """ + QuoteCardProjection.SHARED_COLUMNS + """
                , dm_marked(m) AS share_marked,
                NOT spoiler_open(:viewer, m.sender_id, m.chapter_id) AS share_hidden,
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

        return render(viewer, List.of(row), reveal ? View.REVEAL : View.HISTORY).getFirst();
    }

    /** Keep the print bound until the new message holds it. A post always goes through its own audience check. */
    public Snapshot card(long viewer, long id) {
        return jdbc.sql("SELECT m.* " + VISIBLE + """
                AND m.id = :id AND m.kind = 'QUOTE' AND m.removed_at IS NULL AND q.id IS NOT NULL
                AND NOT social_blocked(:viewer, peer.user_id) FOR SHARE OF m
                """).param("viewer", viewer).param("id", id).query((row, index) -> MessageShareProjection.passage(row))
                .optional().orElseThrow(MessagingAccessService::unavailable);
    }

    public QuoteAnchorResponse anchor(String email, long conversation, long id, boolean reveal) {
        long viewer = access.viewer(email);
        var message = one(viewer, conversation, id, reveal);

        return shares.anchor(message.id(), message.share(), reveal || viewer == message.senderId());
    }

    public Map<Long, DirectMessageResponse> previews(long viewer, List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }

        var rows = jdbc.sql(SELECT + VISIBLE + " AND m.id IN (:ids)").param("viewer", viewer).param("ids", ids)
                .query(DirectMessageQueryService::row).list();

        return render(viewer, rows, View.MAILBOX).stream().collect(Collectors.toMap(DirectMessageResponse::id, Function.identity()));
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
        var items = render(viewer, after == null ? slice.reversed() : slice, View.HISTORY);
        Long older = !items.isEmpty() && (after != null || rows.size() > limit) ? items.getFirst().id() : null;
        Long newer = !items.isEmpty() && (after == null || rows.size() > limit) ? items.getLast().id() : null;

        return new DirectMessagePageResponse(items, older, newer);
    }

    private List<DirectMessageResponse> render(long viewer, List<Row> rows, View view) {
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
                .map(m -> new PostShare(m.id(), m.post(), m.spoiler() && viewer != m.sender(), m.kind() == MessageKind.QUOTE)).toList(),
                view == View.REVEAL, view == View.MAILBOX);
        var snapshots = rows.stream().map(Row::share).filter(Objects::nonNull).map(MessageShareProjection::snapshot).toList();
        LocatorProjection located = locators.locate(snapshots, Snapshot::novelId, Snapshot::chapterId);

        return rows.stream().map(m -> {
            boolean mine = viewer == m.sender();
            var attachment = posts.get(m.id());
            var post = attachment == null ? null : attachment.post();
            var share = attachment == null ? null : attachment.card();

            if (m.share() != null) {
                share = m.share().located(located, view == View.REVEAL, view == View.MAILBOX && !mine);
            }

            boolean missingSource = post != null && !post.available() && view != View.REVEAL
                    && (view == View.MAILBOX || m.text() != null);
            boolean hidden = !mine && ((view == View.MAILBOX && m.spoiler()) || (share != null && share.spoilerHidden())
                    || (post != null && post.spoilerHidden()) || missingSource);
            boolean marked = m.spoiler() || (share != null && share.spoiler()) || (post != null && post.spoiler());
            boolean covered = !hidden && InboxClient.ignoresMark(marked, mine);
            var shown = covered ? m.covered() : m;
            var gif = hidden ? StoredGif.NONE : shown.gif();

            return new DirectMessageResponse(m.id(), m.conversation(), m.sender(), mine ? m.client() : null, m.kind(),
                    hidden ? null : shown.text(), gif.url(), gif.previewUrl(), GifAttachment.favoriteKey(gif.url(), gif.id()),
                    gif.width(), gif.height(), share, post, m.reply(), hidden || covered ? List.of() : mentions.getOrDefault(m.id(), List.of()),
                    reactions.getOrDefault(m.id(), List.of()), m.created(), m.edited(), m.removed(), m.status(), m.spoiler(), hidden);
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
        var status = r.getString("delivery");
        Timestamp edited = r.getTimestamp("edited_at");

        return new Row(r.getLong("id"), r.getLong("conversation_id"), r.getLong("sender_id"), r.getObject("client_id", UUID.class),
                MessageKind.valueOf(r.getString("kind")), r.getString("body"), gifOf(r), MessageShareProjection.read(r),
                r.getObject("post_id", Long.class), replyOf(r), r.getBoolean("is_spoiler"),
                r.getTimestamp("created_at").toInstant(), edited == null ? null : edited.toInstant(), r.getTimestamp("removed_at") != null,
                status == null ? null : DeliveryStatus.valueOf(status)).readable();
    }

    private static @Nullable ReplyResponse replyOf(ResultSet r) throws SQLException {
        Long id = r.getObject("reply_id", Long.class);
        boolean hidden = r.getBoolean("reply_hidden");
        boolean removed = r.getBoolean("reply_removed");

        return id == null ? null : new ReplyResponse(id, r.getLong("reply_sender"), MessageKind.valueOf(r.getString("reply_kind")),
                hidden || removed ? null : r.getString("reply_excerpt"), removed, hidden);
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
            StoredGif gif, @Nullable MessageShareProjection share, @Nullable Long post, @Nullable ReplyResponse reply, boolean spoiler, Instant created,
            @Nullable Instant edited, boolean removed, @Nullable DeliveryStatus status) {

        /** One line in place of the words and the GIF, for a client that would show them despite the mark. */
        Row covered() {
            String line = text == null && gif.url() == null ? null : InboxClient.spoilerLine();

            return new Row(id, conversation, sender, client, kind, line, StoredGif.NONE, share, post, reply, spoiler, created,
                    edited, removed, status);
        }

        /** What the team removes keeps its content for it to bring back: its readers find what a withdrawal leaves. */
        Row readable() {
            return removed ? new Row(id, conversation, sender, client, kind, null, StoredGif.NONE, null, null, null, false, created,
                    null, true, status) : this;
        }
    }
}
