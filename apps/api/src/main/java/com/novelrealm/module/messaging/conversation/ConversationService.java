package com.novelrealm.module.messaging.conversation;

import java.util.Map;
import java.util.function.BooleanSupplier;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityPolicyService;
import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.settings.MessagingSettingsResponse.EffectiveAudience;
import com.novelrealm.module.messaging.settings.MessagingSettingsService;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.module.messaging.stream.MessagingStreamService;
import com.novelrealm.module.messaging.delivery.DirectActivityEvent;
import com.novelrealm.platform.web.ApiException;

@Service
public class ConversationService {

    private final CommunityPolicyService policy;
    private final ApplicationEventPublisher events;
    private final JdbcClient jdbc;
    private final MessagingAccessService access;
    private final MessagingSettingsService settings;
    private final MessagingStreamService stream;

    ConversationService(
            CommunityPolicyService policy,
            JdbcClient jdbc, MessagingAccessService access, MessagingSettingsService settings, MessagingStreamService stream,
            ApplicationEventPublisher events) {
        this.policy = policy;
        this.events = events;
        this.jdbc = jdbc;
        this.access = access;
        this.settings = settings;
        this.stream = stream;
    }

    @Transactional
    long open(long viewer, long peer) {
        access.lockPair(viewer, peer);
        long low = Math.min(viewer, peer);
        long high = Math.max(viewer, peer);
        var existing = jdbc.sql("SELECT id FROM dm_conversation WHERE direct_low = ? AND direct_high = ?")
                .params(low, high).query(Long.class).optional();

        if (existing.isPresent()) {
            // A request the viewer declined waits again for an answer: declining is silent, and never shuts the pair.
            jdbc.sql("UPDATE dm_member SET state = 'REQUEST' WHERE conversation_id = ? AND user_id = ? AND state = 'DECLINED'")
                    .params(existing.get(), viewer).update();
            var context = access.require(viewer, existing.get());

            if (context.firstSender() == null) {
                requireReachable(viewer, peer, ConversationProgress.NEW);
            }

            return existing.get();
        }

        requireReachable(viewer, peer, ConversationProgress.NEW);
        long id = jdbc.sql("INSERT INTO dm_conversation(direct_low, direct_high) VALUES (?, ?) RETURNING id")
                .params(low, high).query(Long.class).single();
        jdbc.sql("INSERT INTO dm_member(conversation_id, user_id, role) VALUES (?, ?, 'OWNER'), (?, ?, 'MEMBER')")
                .params(id, viewer, id, peer).update();

        return id;
    }

    public MessagingReach requireWritable(ConversationAccessProjection context) {
        access.requireContact(context);
        var progress = context.firstSender() == null ? ConversationProgress.NEW
                : context.accepted() ? ConversationProgress.ACCEPTED : ConversationProgress.REQUESTED;

        return requireReachable(context.viewer(), context.peer(), progress);
    }

    public void startOrContinue(ConversationAccessProjection context) {
        MessagingReach reach = requireWritable(context);

        if (reach == MessagingReach.PENDING) {
            throw MessagingAccessService.conflict(MessagingErrorKind.REQUEST_NOT_ACCEPTED);
        }

        if (context.firstSender() != null) {
            return;
        }

        boolean stranger = reach == MessagingReach.REQUEST;

        if (stranger) {
            policy.record(context.viewer(), CommunityPolicyService.Action.REQUEST);

            jdbc.sql("UPDATE dm_member SET state = 'REQUEST' WHERE conversation_id = ? AND user_id = ?")
                    .params(context.id(), context.peer()).update();
        }

        jdbc.sql("UPDATE dm_conversation SET first_sender = ?, started_at = clock_timestamp(), stranger = ? WHERE id = ?")
                .params(context.viewer(), stranger, context.id()).update();
    }

    /** What the sender's next message meets, read once the participants are locked. */
    private MessagingReach requireReachable(long sender, long recipient, ConversationProgress progress) {
        EffectiveAudience audience = settings.get(recipient).effectiveAudience();
        MessagingReach reach = reach(audience, followDirections(sender, recipient),
                () -> jdbc.sql("SELECT social_can_visit(?, ?)").params(sender, recipient).query(Boolean.class).single(), progress);

        if (reach == MessagingReach.CLOSED) {
            throw new ApiException(MessagingErrorKind.RECIPIENT_REFUSES_MESSAGES);
        }

        return reach;
    }

    /** The accepted follows, in both directions. */
    private FollowProjection followDirections(long sender, long recipient) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM social_follow WHERE follower_id = :sender
                            AND followed_id = :recipient AND status = 'FOLLOWING') AS sender_follows,
                       EXISTS (SELECT 1 FROM social_follow WHERE follower_id = :recipient
                            AND followed_id = :sender AND status = 'FOLLOWING') AS recipient_follows
                """).param("sender", sender).param("recipient", recipient).query(FollowProjection.class).single();
    }

    /** What the next message from one member to another would meet: PENDING never tells which side has yet to accept, nor that one declined. */
    public enum MessagingReach { OPEN, REQUEST, PENDING, CLOSED }

    /** Whether the pair ever exchanged a message, then whether both sides accepted it. */
    public enum ConversationProgress { NEW, REQUESTED, ACCEPTED }

    public record FollowProjection(boolean senderFollows, boolean recipientFollows) {}

    /**
     * The one rule of who may write, for a message about to be sent and for a page of candidates. {@code senderReadsRecipient}
     * is asked only for a followers-only audience, so that a page can answer it from the query that reads it.
     */
    public static MessagingReach reach(EffectiveAudience audience, FollowProjection follows, BooleanSupplier senderReadsRecipient,
            ConversationProgress progress) {
        boolean allowed = switch (audience) {
            case EVERYONE -> true;
            case FOLLOWING -> follows.recipientFollows();
            case FOLLOWERS -> follows.senderFollows() && senderReadsRecipient.getAsBoolean();
            case NOBODY -> false;
        };

        if (!allowed) {
            return MessagingReach.CLOSED;
        }

        return switch (progress) {
            case NEW -> follows.recipientFollows() ? MessagingReach.OPEN : MessagingReach.REQUEST;
            case REQUESTED -> MessagingReach.PENDING;
            case ACCEPTED -> MessagingReach.OPEN;
        };
    }

    @Transactional
    public void delete(long viewer, long conversation) {
        var context = access.lock(viewer, conversation);
        access.requireAnswered(context);

        jdbc.sql("""
                INSERT INTO dm_hidden(message_id, user_id) SELECT id, ? FROM dm_message WHERE conversation_id = ?
                ON CONFLICT DO NOTHING
                """).params(viewer, conversation).update();
        jdbc.sql("UPDATE dm_member SET pinned = false, archived = false WHERE conversation_id = ? AND user_id = ?")
                .params(conversation, viewer).update();
        events.publishEvent(new DirectActivityEvent.NoticesChanged(viewer, conversation));
        stream.changed(context, null, EventKind.CONVERSATION, false);
        stream.refreshAlerts(viewer);
    }

    @Transactional
    public void decide(long viewer, long conversation, boolean accept) {
        var context = access.lock(viewer, conversation);

        if (accept) {
            access.requireContact(context);
        }

        if (context.accepted() && accept) {
            return;
        }

        if (!context.state().equals("REQUEST")) {
            throw MessagingAccessService.conflict(MessagingErrorKind.NO_PENDING_REQUEST);
        }

        if (accept) {
            policy.requireNotSuspended(viewer);
        }

        jdbc.sql("UPDATE dm_member SET state = ? WHERE conversation_id = ? AND user_id = ?")
                .params(accept ? "ACTIVE" : "DECLINED", conversation, viewer).update();
        if (accept) {
            events.publishEvent(new DirectActivityEvent(context.peer(), viewer, conversation, null));
        }

        stream.changed(context, null, EventKind.CONVERSATION, accept);
        stream.refreshAlerts(viewer);
    }

    @Transactional
    public void preferences(long viewer, long conversation, DirectConversationRequest.PreferencesRequest request) {
        var context = access.lock(viewer, conversation);

        if (context.firstSender() == null || (!context.state().equals("ACTIVE") && (request.archived() != null || request.pinned() != null))) {
            throw MessagingAccessService.conflict(MessagingErrorKind.CONVERSATION_SORT_REQUIRES_ACCEPTANCE);
        }

        if (Boolean.TRUE.equals(request.pinned())) {
            jdbc.sql("""
                    UPDATE dm_member m SET pinned = false WHERE m.user_id = ? AND m.pinned AND EXISTS (
                        SELECT 1 FROM dm_member p WHERE p.conversation_id = m.conversation_id AND p.user_id <> m.user_id AND NOT
                    """ + MessagingAccessService.readableBy("m", "p") + ")").param(viewer).update();
            long others = jdbc.sql("SELECT count(*) FROM dm_member WHERE user_id = ? AND pinned AND conversation_id <> ?")
                    .params(viewer, conversation).query(Long.class).single();

            if (others >= 3) {
                throw new ApiException(MessagingErrorKind.PIN_LIMIT, Map.of("max", 3));
            }
        }

        jdbc.sql("""
                UPDATE dm_member SET muted = coalesce(?, muted), pinned = coalesce(?, pinned), archived = coalesce(?, archived)
                WHERE conversation_id = ? AND user_id = ?
                """).param(1, request.muted()).param(2, request.pinned()).param(3, request.archived())
                .param(4, conversation).param(5, viewer).update();
        stream.changed(context, null, EventKind.CONVERSATION, false);

        if (request.muted() != null) {
            events.publishEvent(new DirectActivityEvent.NoticesChanged(viewer, conversation));
        }

        if (request.muted() != null || request.archived() != null) {
            stream.refreshAlerts(viewer);
        }
    }

    @Transactional
    public void acknowledge(long viewer, long conversation, long message, boolean read) {
        var context = access.lock(viewer, conversation);
        boolean visible = jdbc.sql("""
                SELECT id FROM dm_message m WHERE id = ? AND conversation_id = ? AND NOT
                """ + MessagingAccessService.hiddenFrom("m", "?")).params(message, conversation, viewer).query(Long.class).optional().isPresent();

        if (!visible) {
            throw MessagingAccessService.unavailable();
        }

        boolean shareDelivery = context.accepted() && !context.closed();
        boolean shareRead = read && shareDelivery && settings.get(viewer).readReceipts();
        var rows = jdbc.sql("""
                SELECT read_id, delivered_id, seen_id FROM dm_member WHERE conversation_id = ? AND user_id = ?
                """).params(conversation, viewer).query(Watermark.class).single();
        boolean publicChange = (shareRead && message > rows.seenId()) || (shareDelivery && message > rows.deliveredId());

        if (!publicChange && (!read || message <= rows.readId())) {
            return;
        }

        jdbc.sql("""
                UPDATE dm_member SET read_id = greatest(read_id, ?), delivered_id = greatest(delivered_id, ?),
                    seen_id = greatest(seen_id, ?) WHERE conversation_id = ? AND user_id = ?
                """).params(read ? message : 0, shareDelivery ? message : 0, shareRead ? message : 0, conversation, viewer).update();
        stream.changed(context, message, EventKind.RECEIPT, publicChange);

        if (read && message > rows.readId()) {
            stream.refreshAlerts(viewer);
        }
    }

    @Transactional
    public void typing(long viewer, long conversation, boolean typing) {
        var context = access.lock(viewer, conversation);
        access.requireAccepted(context);
        requireReachable(viewer, context.peer(), ConversationProgress.ACCEPTED);

        if (typing) {
            policy.requireNotSuspended(viewer);
        }

        stream.typing(context, typing);
    }

    private record Watermark(long readId, long deliveredId, long seenId) {}
}
