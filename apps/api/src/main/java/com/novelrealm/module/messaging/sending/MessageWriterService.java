package com.novelrealm.module.messaging.sending;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.composition.MessageContentValidator;
import com.novelrealm.module.messaging.composition.MessageKind;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.share.MessageShareResponse;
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
                SELECT id, fingerprint, EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = m.sender_id) AS hidden
                FROM dm_message m WHERE sender_id = ? AND client_id = ?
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

    long send(ConversationAccessProjection context, UUID clientId, MessageContentValidator content, @Nullable MessageShareResponse share) {
        long viewer = context.viewer();
        long conversation = context.id();
        String fingerprint = content.fingerprint(conversation);

        if (content.reply() != null && requireMessage(viewer, conversation, content.reply()).removed()) {
            throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_REMOVED);
        }

        policy.record(viewer, CommunityPolicyService.Action.MESSAGE);
        var gif = content.gif();
        long id = jdbc.sql("""
                INSERT INTO dm_message(conversation_id, sender_id, client_id, fingerprint, kind, body, gif_url, gif_preview_url,
                    gif_id, gif_width, gif_height, reply_to_id,
                    novel_id, chapter_id, quote_id, block_index, novel_title, chapter_number, cover_url, quote_text, post_id)
                VALUES (:conversation, :sender, :client, :fingerprint, :kind, :body, :gif, :gifPreview,
                    :gifId, :gifWidth, :gifHeight, :reply,
                    :novel, :chapter, :quote, :block, :title, :number, :cover, :excerpt, :post) RETURNING id
                """).param("conversation", conversation).param("sender", viewer).param("client", clientId).param("fingerprint", fingerprint)
                .param("kind", content.kind().name()).param("body", content.text()).param("reply", content.reply())
                .param("gif", gif == null ? null : gif.url()).param("gifPreview", gif == null ? null : gif.previewUrl())
                .param("gifId", gif == null ? null : gif.providerId()).param("gifWidth", gif == null ? null : gif.width())
                .param("gifHeight", gif == null ? null : gif.height())
                .param("novel", share == null ? null : share.novelId()).param("chapter", share == null ? null : share.chapterId())
                .param("quote", share == null ? null : share.quoteId()).param("block", share == null ? null : share.blockIndex())
                .param("title", share == null ? null : share.novelTitle()).param("number", share == null ? null : share.chapterNumber())
                .param("cover", share == null ? null : share.coverUrl()).param("excerpt", share == null ? null : share.quoteText())
                .param("post", content.kind() == MessageKind.POST ? content.object() : null)
                .query(Long.class).single();

        replaceMentions(id, viewer, content.mentions());
        // A message received while muted must not ring later, even if its push is delayed until after unmute.
        jdbc.sql("UPDATE dm_member SET alert_after_id = ? WHERE conversation_id = ? AND user_id = ? AND muted")
                .params(id, conversation, context.peer()).update();
        stream.changed(context, id, EventKind.MESSAGE, true);
        events.publishEvent(new DirectPushEvent(context.peer(), conversation, id));

        return id;
    }

    public MessageProjection requireMessage(long viewer, long conversation, long id) {
        return jdbc.sql("""
                SELECT id, sender_id, kind, removed_at IS NOT NULL AS removed FROM dm_message m
                WHERE id = ? AND conversation_id = ? AND NOT EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = m.id AND h.user_id = ?)
                """).params(id, conversation, viewer).query(MessageProjection.class).optional().orElseThrow(MessagingAccessService::unavailable);
    }

    public void replaceMentions(long message, long viewer, List<Long> users) {
        var visible = directory.directMentionCards(users, viewer, true);

        if (users.size() != visible.size()) {
            throw MessagingAccessService.invalid(MessagingErrorKind.MENTION_UNAVAILABLE);
        }

        jdbc.sql("DELETE FROM dm_mention WHERE message_id = ?").param(message).update();

        for (long user : users) {
            jdbc.sql("INSERT INTO dm_mention(message_id, user_id) VALUES (?, ?)").params(message, user).update();
        }
    }

    public record MessageProjection(long id, long senderId, MessageKind kind, boolean removed) {}
    private record Receipt(long id, String fingerprint, boolean hidden) {}
}
