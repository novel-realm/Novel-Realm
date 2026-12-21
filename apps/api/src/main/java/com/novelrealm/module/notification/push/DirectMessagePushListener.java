package com.novelrealm.module.notification.push;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.delivery.DirectPushEvent;
import com.novelrealm.module.messaging.delivery.MessagingPushService;
import com.novelrealm.module.social.follow.MemberBlockedEvent;

@Component
class DirectMessagePushListener {

    private static final String DIRECT = "direct-messages";
    private static final Duration WINDOW = Duration.ofSeconds(2);
    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private final TaskScheduler scheduler;
    private final MessagingPushService messages;
    private final PushDispatchListener dispatcher;

    DirectMessagePushListener(MessagingPushService messages, PushDispatchListener dispatcher,
            TaskScheduler scheduler) {
        this.scheduler = scheduler;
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
    void blocked(MemberBlockedEvent event) {
        refresh(event.viewer());
        refresh(event.member());
    }

    @TransactionalEventListener
    void changed(DirectAlertEvent event) {
        refresh(event.recipientId());
    }

    /** Coalesce a burst of receipts without postponing a refresh indefinitely while a chat is active. */
    private void refresh(long recipient) {
        if (pending.add(recipient)) {
            try {
                scheduler.schedule(() -> dispatchRefresh(recipient), scheduler.getClock().instant().plus(WINDOW));
            } catch (RuntimeException ex) {
                pending.remove(recipient);

                throw ex;
            }
        }
    }

    private void dispatchRefresh(long recipient) {
        pending.remove(recipient);
        dispatcher.refresh(recipient, DIRECT);
    }
}
