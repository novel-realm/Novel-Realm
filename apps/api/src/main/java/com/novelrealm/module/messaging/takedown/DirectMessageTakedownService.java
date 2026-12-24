package com.novelrealm.module.messaging.takedown;

import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.messaging.delivery.DirectActivityEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent;
import com.novelrealm.module.messaging.stream.MessagingEvent.EventKind;
import com.novelrealm.module.messaging.stream.MessagingStreamService;

/**
 * Removes a private message in the name of the team, and brings it back. Its row keeps its content, which both members
 * read as removed; one its sender withdraws keeps nothing.
 */
@Service
@Transactional
public class DirectMessageTakedownService {

    private final JdbcClient jdbc;
    private final MessagingStreamService stream;
    private final ApplicationEventPublisher events;

    DirectMessageTakedownService(JdbcClient jdbc, MessagingStreamService stream, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.stream = stream;
        this.events = events;
    }

    /** Whether it was shown and is now hidden. A message removed already gives false: nothing tells who removed it. */
    public boolean hide(long id) {
        return change(id, """
                UPDATE dm_message SET removed_at = clock_timestamp() WHERE id = ? AND removed_at IS NULL
                RETURNING id, conversation_id, sender_id
                """);
    }

    /** Leaves a message its sender withdrew as it is: it has no content left. */
    public void restore(long id) {
        change(id, """
                UPDATE dm_message SET removed_at = NULL WHERE id = ? AND removed_at IS NOT NULL
                    AND coalesce(body, gif_url, novel_id::text, post_id::text) IS NOT NULL
                RETURNING id, conversation_id, sender_id
                """);
    }

    private boolean change(long id, String update) {
        Optional<Message> changed = jdbc.sql(update).param(id).query(Message.class).optional();
        changed.ifPresent(this::publish);

        return changed.isPresent();
    }

    /** Both screens read the message again, the alert of the recipient follows, and so does the sender's bell. */
    private void publish(Message message) {
        List<Long> members = jdbc.sql("SELECT user_id FROM dm_member WHERE conversation_id = ? ORDER BY user_id")
                .param(message.conversationId()).query((row, index) -> row.getLong("user_id")).list();

        for (long member : members) {
            events.publishEvent(new MessagingEvent(member, message.conversationId(), message.id(), EventKind.UPDATED, null));

            if (member != message.senderId()) stream.refreshAlerts(member);
        }

        events.publishEvent(new DirectActivityEvent.NoticesChanged(message.senderId(), message.conversationId()));
    }

    private record Message(long id, long conversationId, long senderId) {}
}
