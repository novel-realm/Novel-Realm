package com.novelrealm.module.notification.push;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.module.social.follow.MemberRestrictionEvent;

@Component
class DirectMessagePushListener {

    private static final String DIRECT = "direct-messages";
    private final MessagingPushService messages;
    private final PushDispatchListener dispatcher;

    DirectMessagePushListener(MessagingPushService messages, PushDispatchListener dispatcher) {
        this.messages = messages;
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener
    void message(DirectPushEvent event) {
        dispatcher.submit(event.recipientId(), () -> messages.payload(event).ifPresent(data -> {
            String kind = "REQUEST".equals(data.get("previewKind")) ? "DM_REQUEST" : "DIRECT_MESSAGE";
            var content = new PushDispatchListener.Content(data, () -> messages.payload(event).filter(data::equals).isPresent());

            dispatcher.visible(event.recipientId(), kind, event.messageId(), () -> Optional.of(content));
        }));
    }

    @TransactionalEventListener
    void restricted(MemberRestrictionEvent event) {
        if (event.block()) {
            dispatcher.refresh(event.viewer(), DIRECT);
            dispatcher.refresh(event.member(), DIRECT);
        }
    }

    @TransactionalEventListener
    void changed(DirectAlertEvent event) {
        dispatcher.refresh(event.recipientId(), DIRECT);
    }
}
