package com.novelrealm.module.messaging.interaction;

import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.discussion.message.EmojiValidator;
import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.composition.DirectMessageRequest.EditRequest;
import com.novelrealm.module.messaging.composition.MessageContentValidator;
import com.novelrealm.module.messaging.conversation.ConversationService;
import com.novelrealm.module.messaging.history.DirectMessageQueryService;
import com.novelrealm.module.messaging.history.DirectMessageResponse;
import com.novelrealm.module.messaging.sending.MessageWriterService;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.module.messaging.stream.MessagingStreamService;
import com.novelrealm.module.messaging.delivery.DirectActivityEvent;

@Service
@Transactional
public class MessageInteractionService {

    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final MessagingAccessService access;
    private final ConversationService conversations;
    private final DirectMessageQueryService messages;
    private final MessageWriterService writer;
    private final MessagingStreamService stream;

    MessageInteractionService(
            CommunityPolicyService policy,
            JdbcClient jdbc, MessagingAccessService access, MessageWriterService writer, MessagingStreamService stream,
            ApplicationEventPublisher events, ConversationService conversations, DirectMessageQueryService messages) {
        this.messages = messages;
        this.conversations = conversations;
        this.policy = policy;
        this.events = events;
        this.jdbc = jdbc;
        this.access = access;
        this.writer = writer;
        this.stream = stream;
    }

    public DirectMessageResponse edit(String email, long conversation, long id, EditRequest request) {
        long viewer = access.viewer(email);
        var context = access.lock(viewer, conversation);
        conversations.requireWritable(context);
        var message = writer.requireMessage(viewer, conversation, id);

        if (message.senderId() != viewer) {
            throw MessagingAccessService.unavailable();
        }

        if (message.removed()) {
            throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_NOT_EDITABLE);
        }

        var mentions = MessageContentValidator.mentions(request.mentionedUserIds());
        String text = MessageContentValidator.text(message.kind(), request.text(), mentions);
        boolean spoiler = request.spoiler() == null ? message.spoiler() : request.spoiler();
        boolean relinked = writer.linkMentions(id, viewer, text, mentions);

        if (relinked || !Objects.equals(message.body(), text) || message.spoiler() != spoiler) {
            revise(context, id, text, spoiler);
        }

        return messages.one(viewer, conversation, id, false);
    }

    private void revise(ConversationAccessProjection context, long id, @Nullable String text, boolean spoiler) {
        policy.record(context.viewer(), CommunityPolicyService.Action.MESSAGE);
        int changed = jdbc.sql("""
                UPDATE dm_message SET body = ?, is_spoiler = ?, edited_at = clock_timestamp()
                WHERE id = ? AND removed_at IS NULL
                """).param(1, text).param(2, spoiler).param(3, id).update();

        if (changed == 0) {
            throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_NOT_EDITABLE);
        }

        stream.changed(context, id, EventKind.UPDATED, true);
        stream.refreshPeerAlerts(context);
    }

    public void unsend(long viewer, long conversation, long id) {
        var context = access.lock(viewer, conversation);
        var message = writer.requireMessage(viewer, conversation, id);

        if (message.senderId() != viewer) {
            throw MessagingAccessService.unavailable();
        }

        // The team may have removed it and kept its content: nothing brings back what its sender withdraws.
        if (message.removed()) {
            erase(id);

            return;
        }

        // The member who placed the block may still lift it to report this message.
        if (context.blocked()) {
            throw MessagingAccessService.conflict(MessagingErrorKind.RECIPIENT_REFUSES_MESSAGES);
        }

        erase(id);
        events.publishEvent(new DirectActivityEvent.NoticesChanged(viewer, conversation));
        stream.changed(context, id, EventKind.UPDATED, true);
        stream.refreshPeerAlerts(context);
    }

    private void erase(long id) {
        jdbc.sql("""
                UPDATE dm_message SET removed_at = coalesce(removed_at, clock_timestamp()), edited_at = NULL,
                    body = NULL, is_spoiler = false, gif_url = NULL,
                    gif_preview_url = NULL, gif_id = NULL, gif_width = NULL, gif_height = NULL,
                    novel_id = NULL, chapter_id = NULL, quote_id = NULL, block_index = NULL, novel_title = NULL,
                    chapter_number = NULL, cover_url = NULL, quote_text = NULL, quote_spoiler = NULL,
                    post_id = NULL, reply_to_id = NULL WHERE id = ?
                """).param(id).update();
        jdbc.sql("DELETE FROM dm_mention WHERE message_id = ?").param(id).update();
        jdbc.sql("DELETE FROM dm_reaction WHERE message_id = ?").param(id).update();
    }

    public void hide(long viewer, long conversation, long id) {
        var context = access.lock(viewer, conversation);
        access.requireAnswered(context);

        int changed = jdbc.sql("""
                INSERT INTO dm_hidden(message_id, user_id) SELECT id, ? FROM dm_message WHERE id = ? AND conversation_id = ?
                ON CONFLICT DO NOTHING
                """).params(viewer, id, conversation).update();

        if (changed > 0) {
            events.publishEvent(new DirectActivityEvent.NoticesChanged(viewer, conversation));
            stream.changed(context, id, EventKind.UPDATED, false);
            stream.refreshAlerts(viewer);

            return;
        }

        boolean known = jdbc.sql("SELECT EXISTS (SELECT 1 FROM dm_message WHERE id = ? AND conversation_id = ?)")
                .params(id, conversation).query(Boolean.class).single();

        if (!known) {
            throw MessagingAccessService.unavailable();
        }
    }

    public void reaction(long viewer, long conversation, long id, @Nullable String emoji) {
        var context = access.lock(viewer, conversation);
        access.requireAccepted(context);
        var message = writer.requireMessage(viewer, conversation, id);

        if (message.removed()) {
            throw MessagingAccessService.conflict(MessagingErrorKind.MESSAGE_REMOVED);
        }

        if (emoji == null) {
            int removed = jdbc.sql("DELETE FROM dm_reaction WHERE message_id = ? AND user_id = ?").params(id, viewer).update();

            if (removed > 0) policy.recordWithdrawal(viewer, CommunityPolicyService.Action.REACTION);

            if (removed > 0 && message.senderId() != viewer) {
                events.publishEvent(new DirectActivityEvent.ReactionRemoved(context.peer(), id));
            }
        } else {
            var single = EmojiValidator.sanitize(emoji)
                    .orElseThrow(() -> MessagingAccessService.invalid(MessagingErrorKind.MESSAGE_EMOJI_REQUIRED));
            int changed = jdbc.sql("""
                    INSERT INTO dm_reaction(message_id, user_id, emoji) VALUES (?, ?, ?)
                    ON CONFLICT (message_id, user_id) DO UPDATE SET emoji = excluded.emoji
                    WHERE dm_reaction.emoji <> excluded.emoji
                    """).params(id, viewer, single).update();

            if (changed > 0) policy.record(viewer, CommunityPolicyService.Action.REACTION);

            if (changed > 0 && message.senderId() != viewer) {
                events.publishEvent(new DirectActivityEvent(context.peer(), viewer, conversation, id));
            }
        }

        stream.changed(context, id, EventKind.UPDATED, true);
    }
}
