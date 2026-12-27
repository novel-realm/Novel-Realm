package com.novelrealm.module.notification.stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.notification.bell.NotificationCreatedEvent;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.notification.social.SocialNoticeEvent;

/**
 * Moves the streams of the bell once a change of the bell is committed: a notification rolled back is never announced,
 * and the count a client reads is the one the database holds.
 */
@Component
class NotificationStreamListener {

    private final NotificationStreamService streamService;

    NotificationStreamListener(NotificationStreamService streamService) {
        this.streamService = streamService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onCreated(NotificationCreatedEvent event) {
        streamService.announce(event.recipientId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onSocial(SocialNoticeEvent event) {
        streamService.announce(event.recipientId());
    }

    @TransactionalEventListener
    void onPublication(SocialNoticeEvent.Publication event) {
        event.notices().forEach(notice -> streamService.announce(notice.recipientId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onRead(NotificationReadEvent event) {
        streamService.announce(event.userId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onAccountDeleted(AccountDeletedEvent event) {
        streamService.close(event.userId());
    }
}
