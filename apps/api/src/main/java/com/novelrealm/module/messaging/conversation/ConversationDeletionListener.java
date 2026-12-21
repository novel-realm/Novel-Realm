package com.novelrealm.module.messaging.conversation;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;

/** Keeps the conversation and the other reader's view of it, including hidden messages and declined requests. */
@Component
class ConversationDeletionListener {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    ConversationDeletionListener(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        long member = event.userId();

        // Without settings receipts default to enabled. Clear the private read positions before dropping the settings.
        jdbc.sql("""
                UPDATE dm_member SET read_id = 0, seen_id = 0, alert_after_id = 0, muted = false, archived = false, pinned = false
                WHERE user_id = ?
                """).param(member).update();
        jdbc.sql("DELETE FROM dm_settings WHERE user_id = ?").param(member).update();
        jdbc.sql("DELETE FROM dm_hidden WHERE user_id = ?").param(member).update();
        jdbc.sql("DELETE FROM dm_mention WHERE user_id = ?").param(member).update();

        // MessagingStreamService sends these only after the deletion commits.
        var refreshes = jdbc.sql("""
                SELECT p.user_id, p.conversation_id FROM dm_member m JOIN dm_member p USING (conversation_id)
                JOIN users u ON u.id = p.user_id
                WHERE m.user_id = ? AND p.user_id <> m.user_id AND u.deleted_at IS NULL AND
                """ + MessagingAccessService.readableBy("p", "m")).param(member).query((row, index) ->
                    new MessagingEvent(row.getLong(1), row.getLong(2), null, EventKind.CONVERSATION, null)).list();
        refreshes.forEach(refresh -> {
            events.publishEvent(refresh);
            events.publishEvent(new DirectAlertEvent(refresh.recipient()));
        });
    }
}
