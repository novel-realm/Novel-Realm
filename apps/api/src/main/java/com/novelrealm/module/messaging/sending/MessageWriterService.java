package com.novelrealm.module.messaging.sending;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.message.MentionValidator;
import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.composition.DirectMessageRequest;
import com.novelrealm.module.messaging.composition.MessageContentValidator;
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.share.MessageShareService.Snapshot;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.module.messaging.stream.MessagingStreamService;
import com.novelrealm.platform.web.ApiException;

@Service
public class MessageWriterService {

    private final CommunityPolicyService policy;
    private final JdbcClient jdbc;
    private final UserDirectoryService directory;
    private final MessagingStreamService stream;
    private final ApplicationEventPublisher events;

    MessageWriterService(
            CommunityPolicyService policy,
            JdbcClient jdbc, UserDirectoryService directory, MessagingStreamService stream, ApplicationEventPublisher events) {
        this.policy = policy;
        this.jdbc = jdbc;
        this.directory = directory;
        this.stream = stream;
        this.events = events;
    }

    Optional<Long> prior(long sender, UUID clientId, String fingerprint) {
        return jdbc.sql("""
                SELECT id, fingerprint,
                """ + MessagingAccessService.hiddenFrom("m", "m.sender_id") + """
                 AS hidden FROM dm_message m WHERE sender_id = ? AND client_id = ?
                """).params(sender, clientId).query(Receipt.class).optional().map(receipt -> {
                    if (!receipt.fingerprint().equals(fingerprint)) {
                        throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_KEY_REUSED);
                    }

                    if (receipt.hidden()) {
                        throw new ApiException(MessagingErrorKind.MESSAGE_DELETED_BY_YOU);
                    }

                    return receipt.id();
                });
    }

    long send(ConversationAccessProjection context, UUID clientId, MessageContentValidator content, @Nullable Snapshot share) {
        long viewer = context.viewer();
        long conversation = context.id();
        String fingerprint = content.fingerprint(conversation);

        if (content.reply() != null && requireMessage(viewer, conversation, content.reply()).removed()) {
            throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_REMOVED);
        }

        policy.record(viewer, CommunityPolicyService.Action.MESSAGE);
        var gif = content.gif();
        long id = jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body, is_spoiler, gif_url, gif_preview_url,
                    gif_id, gif_width, gif_height, reply_to_id,
                    novel_id, chapter_id, quote_id, block_index, novel_title, chapter_number, cover_url, quote_text, post_id, print_id)
                VALUES (:conversation, :sender, :client, :fingerprint, :kind, :body, :spoiler, :gif, :gifPreview,
                    :gifId, :gifWidth, :gifHeight, :reply,
                    :novel, :chapter, :quote, :block, :title, :number, :cover, :excerpt, :post, :print) RETURNING id
                """).param("conversation", conversation).param("sender", viewer).param("client", clientId).param("fingerprint", fingerprint)
                .param("kind", content.kind().name()).param("body", content.text()).param("spoiler", content.spoiler() || (share != null && share.spoiler()))
                .param("reply", content.reply())
                .param("gif", gif == null ? null : gif.url()).param("gifPreview", gif == null ? null : gif.previewUrl())
                .param("gifId", gif == null ? null : gif.providerId()).param("gifWidth", gif == null ? null : gif.width())
                .param("gifHeight", gif == null ? null : gif.height())
                .param("novel", share == null ? null : share.novelId()).param("chapter", share == null ? null : share.chapterId())
                .param("quote", share == null ? null : share.quoteId()).param("block", share == null ? null : share.blockIndex())
                .param("title", share == null ? null : share.novelTitle()).param("number", share == null ? null : share.chapterNumber())
                .param("cover", share == null ? null : share.coverUrl()).param("excerpt", share == null ? null : share.quoteText())
                .param("print", share == null ? null : share.printId()).param("post", content.postId())
                .query(Long.class).single();

        linkMentions(id, viewer, content.text(), content.mentions());

        // A message received while muted must not ring later, even if its push is delayed until after unmute. Any other
        // message takes the conversation out of the recipient's archives, for them to find what rang.
        jdbc.sql("""
                UPDATE dm_member SET alert_after_id = CASE WHEN muted THEN ? ELSE alert_after_id END, archived = archived AND muted
                WHERE conversation_id = ? AND user_id = ? AND (muted OR archived)
                """).params(id, conversation, context.peer()).update();
        stream.changed(context, id, EventKind.MESSAGE, true);
        events.publishEvent(new DirectPushEvent(context.peer(), conversation, id));

        return id;
    }

    public MessageProjection requireMessage(long viewer, long conversation, long id) {
        return jdbc.sql("""
                SELECT id, sender_id, kind, body, is_spoiler AS spoiler, removed_at IS NOT NULL AS removed FROM dm_message m
                WHERE id = ? AND conversation_id = ? AND NOT
                """ + MessagingAccessService.hiddenFrom("m", "?")).params(id, conversation, viewer).query(MessageProjection.class).optional().orElseThrow(MessagingAccessService::unavailable);
    }

    /** Keep a written handle across renames. Refusing an unavailable mention could reveal a block. */
    public boolean linkMentions(long message, long viewer, @Nullable String text, List<Long> users) {
        var previous = jdbc.sql("SELECT user_id, handle FROM dm_mention WHERE message_id = ?").param(message)
                .query((r, i) -> new Mention(r.getLong(1), r.getString(2))).list();
        var cards = directory.directMentionCards(users, viewer, true);
        var picked = users.stream().map(cards::get).filter(Objects::nonNull)
                .map(card -> new Mention(card.id(), card.pseudo())).toList();
        Set<String> written = MentionValidator.written(text, Stream.concat(previous.stream(), picked.stream())
                .map(Mention::handle).toList());
        Set<String> kept = new HashSet<>();
        int changes = 0;

        for (Mention mention : previous) {
            if (written.contains(mention.handle())) {
                kept.add(mention.handle());
            } else {
                changes += jdbc.sql("DELETE FROM dm_mention WHERE message_id = ? AND user_id = ?").params(message, mention.userId()).update();
            }
        }

        int remaining = DirectMessageRequest.MAX_MENTIONS - kept.size();

        for (Mention mention : picked) {
            if (remaining > 0 && written.contains(mention.handle()) && !kept.contains(mention.handle())) {
                int added = jdbc.sql("INSERT INTO dm_mention(message_id, user_id, handle) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
                        .params(message, mention.userId(), mention.handle()).update();
                remaining -= added;
                changes += added;
            }
        }

        return changes != 0;
    }

    public record MessageProjection(long id, long senderId, MessageKind kind, @Nullable String body, boolean spoiler, boolean removed) {}
    private record Mention(long userId, String handle) {}
    private record Receipt(long id, String fingerprint, boolean hidden) {}
}
