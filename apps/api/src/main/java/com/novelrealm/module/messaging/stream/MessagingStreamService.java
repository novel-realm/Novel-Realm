package com.novelrealm.module.messaging.stream;

import java.time.Instant;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.messaging.access.ConversationAccessProjection;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.module.social.follow.MemberRestrictionEvent;
import com.novelrealm.platform.stream.EventStreamService;
import com.novelrealm.platform.stream.InboxClient;

@Service
public class MessagingStreamService {

    private final EventStreamService streams;
    private final ApplicationEventPublisher events;

    private final MessagingAccessService access;

    MessagingStreamService(EventStreamService streams, ApplicationEventPublisher events, MessagingAccessService access) {
        this.access = access;
        this.streams = streams;
        this.events = events;
    }

    /**
     * Opens a stream of the user, which replaces the stream the same device opened before: a device that reconnects
     * never evicts the user's other devices, as a limit by count did once the streams it left behind added up. The
     * stream of a device also carries the discussion of the chapters it follows (module discussion, live).
     */
    @Transactional(readOnly = true)
    public SseEmitter open(String email, @Nullable String device, InboxClient client) {
        long user = access.viewer(email);

        return streams.openMember(user, device, "messaging:" + user, client.topic(user));
    }

    public void changed(ConversationAccessProjection context, @Nullable Long message, EventKind kind, boolean peer) {
        events.publishEvent(new MessagingEvent(context.viewer(), context.id(), message, kind, null));

        if (peer && !context.closed() && !context.peerState().equals("DECLINED")) {
            events.publishEvent(new MessagingEvent(context.peer(), context.id(), message, kind, null));
        }
    }

    public void refreshAlerts(long recipient) {
        events.publishEvent(new DirectAlertEvent(recipient));
    }

    public void refreshPeerAlerts(ConversationAccessProjection context) {
        if (!context.closed()) {
            refreshAlerts(context.peer());
        }
    }

    public void typing(ConversationAccessProjection context, boolean typing) {
        events.publishEvent(new MessagingEvent(context.peer(), context.id(), null, EventKind.TYPING, typing));
    }

    @TransactionalEventListener
    void committed(MessagingEvent event) {
        var expiresAt = Boolean.TRUE.equals(event.typing()) ? Instant.now().plusSeconds(5) : null;
        streams.publish("messaging:" + event.recipient(), "messaging", () -> {
            if (!access.visible(event.recipient(), event.conversationId())) {
                return refresh();
            }

            return new MessagingEvent.MessagingStreamResponse(event.conversationId(), event.messageId(), event.kind(), event.typing(), expiresAt);
        });
    }

    @TransactionalEventListener
    void restricted(MemberRestrictionEvent event) {
        if (event.block()) {
            streams.publish("messaging:" + event.viewer(), "messaging", MessagingStreamService::refresh);
            streams.publish("messaging:" + event.member(), "messaging", MessagingStreamService::refresh);
        }
    }

    private static MessagingEvent.MessagingStreamResponse refresh() {
        return new MessagingEvent.MessagingStreamResponse(null, null, EventKind.REFRESH, null, null);
    }

    @TransactionalEventListener
    void deleted(AccountDeletedEvent event) {
        streams.closeMember(event.userId());
    }
}
