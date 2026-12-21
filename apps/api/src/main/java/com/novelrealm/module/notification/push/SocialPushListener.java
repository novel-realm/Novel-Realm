package com.novelrealm.module.notification.push;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.module.notification.social.SocialNoticeEvent;

@Component
class SocialPushListener {

    private final SocialInboxService inbox;
    private final PushDispatchListener dispatcher;

    SocialPushListener(SocialInboxService inbox, PushDispatchListener dispatcher) {
        this.inbox = inbox;
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener
    void created(SocialNoticeEvent event) {
        dispatcher.submit(event.recipientId(), () -> dispatcher.visible(
                event.recipientId(), event.kind(), event.id(), () -> content(event)));
    }

    private Optional<PushDispatchListener.Content> content(SocialNoticeEvent event) {
        if (!inbox.eligible(event)) {
            return Optional.empty();
        }

        var data = Map.of("payloadType", "INBOX", "recipientId", Long.toString(event.recipientId()),
                "seq", Long.toString(event.seq()), "type", event.kind());

        return Optional.of(new PushDispatchListener.Content(data, () -> inbox.eligible(event)));
    }
}
