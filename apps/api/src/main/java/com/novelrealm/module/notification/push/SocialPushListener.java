package com.novelrealm.module.notification.push;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.notification.device.PushDeviceService;
import com.novelrealm.module.notification.social.SocialInboxService;
import com.novelrealm.module.notification.social.SocialNoticeEvent;

@Component
class SocialPushListener {

    private static final int BATCH_SIZE = 128;

    private final PushDeviceService devices;
    private final SocialInboxService inbox;
    private final PushDispatchListener dispatcher;

    SocialPushListener(SocialInboxService inbox, PushDispatchListener dispatcher, PushDeviceService devices) {
        this.devices = devices;
        this.inbox = inbox;
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener
    void created(SocialNoticeEvent event) {
        dispatcher.submit(event.recipientId(), () -> deliver(List.of(event)));
    }

    /** One slot per batch leaves room for ordinary notifications even when thousands follow a member. */
    @TransactionalEventListener
    void published(SocialNoticeEvent.Publication publication) {
        var notices = publication.notices();

        for (int start = 0; start < notices.size(); start += BATCH_SIZE) {
            var batch = notices.subList(start, Math.min(start + BATCH_SIZE, notices.size()));
            dispatcher.submit(batch.getFirst().recipientId(), () -> deliver(batch));
        }
    }

    private void deliver(List<SocialNoticeEvent> batch) {
        var recipients = batch.stream().map(SocialNoticeEvent::recipientId).toList();
        var tokens = devices.tokensByMember(recipients, batch.getFirst().kind());
        var pending = batch.stream().filter(notice -> tokens.containsKey(notice.recipientId())).toList();

        if (pending.isEmpty()) {
            return;
        }

        var eligible = inbox.eligibleSequences(pending);

        for (var notice : pending) {
            if (eligible.contains(notice.seq())) {
                var delivery = new PushDispatchListener.Delivery(notice.recipientId(), notice.kind(), notice.id(), () -> content(notice));
                dispatcher.visible(delivery, tokens.getOrDefault(notice.recipientId(), List.of()));
            }
        }
    }

    private Optional<PushDispatchListener.Content> content(SocialNoticeEvent event) {
        var data = Map.of("payloadType", "INBOX", "recipientId", Long.toString(event.recipientId()),
                "seq", Long.toString(event.seq()), "type", event.kind());

        return Optional.of(new PushDispatchListener.Content(data, () -> inbox.eligible(event)));
    }
}
