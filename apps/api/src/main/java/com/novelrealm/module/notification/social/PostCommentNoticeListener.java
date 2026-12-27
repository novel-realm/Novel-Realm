package com.novelrealm.module.notification.social;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.discussion.message.MentionPostedEvent;
import com.novelrealm.module.discussion.message.MessagePostedEvent;
import com.novelrealm.module.discussion.message.ReactionPostedEvent;
import com.novelrealm.module.discussion.message.ReplyPostedEvent;
import com.novelrealm.module.discussion.message.SourceKind;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;

/** A post comment has one receipt per reader, shared with any earlier follower notice. */
@Component
class PostCommentNoticeListener {

    private static final String WRITE = """
            INSERT INTO social_notice AS n(user_id, actor_id, post_id, reply_id, kind)
            SELECT :reader, :actor, p.id, :reply,
                CASE WHEN p.author_id = :reader AND :kind = 'POST_COMMENT_REPLY' THEN 'POST_REPLY' ELSE :kind END
            FROM social_post p WHERE p.id = :post AND p.hidden_at IS NULL
                AND notification_visible(:reader, :actor, 'POST_COMMENT', :reply)
            ON CONFLICT (reply_id, user_id) WHERE reply_id IS NOT NULL DO UPDATE
            SET actor_id = excluded.actor_id, seq = excluded.seq, created_at = excluded.created_at,
                kind = excluded.kind, follow_id = NULL, is_read = false, reminder = false
            WHERE n.kind IN ('FOLLOWED_REPLY', 'POST_COMMENT_REACTION')
            RETURNING user_id AS recipient_id, id, seq, kind
            """;

    private final JdbcClient jdbc;
    private final NotificationService bell;
    private final ApplicationEventPublisher events;

    PostCommentNoticeListener(JdbcClient jdbc, NotificationService bell, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.bell = bell;
        this.events = events;
    }

    @EventListener
    void reply(ReplyPostedEvent event) {
        var message = event.message();
        announce(event.recipientId(), message.authorId(), message, "POST_COMMENT_REPLY");
    }

    @EventListener
    void mention(MentionPostedEvent event) {
        var message = event.message();
        announce(event.recipientId(), message.authorId(), message, "POST_COMMENT_MENTION");
    }

    @EventListener
    void reaction(ReactionPostedEvent event) {
        var message = event.message();
        announce(message.authorId(), event.reactorId(), message, "POST_COMMENT_REACTION");
    }

    private void announce(long reader, long actor, MessagePostedEvent message, String kind) {
        if (message.kind() != SourceKind.POST_COMMENT || reader == actor || !bell.lockActive(reader)) {
            return;
        }

        jdbc.sql(WRITE).param("reader", reader).param("actor", actor).param("post", message.locationId())
                .param("reply", message.messageId()).param("kind", kind)
                .query(SocialNoticeEvent.class).optional().ifPresent(events::publishEvent);
    }

    @EventListener
    void withdrawn(ReactionPostedEvent.Withdrawn event) {
        var message = event.message();

        if (message.kind() != SourceKind.POST_COMMENT) {
            return;
        }

        bell.lockForUser(message.authorId());
        // Both statements see the same snapshot, so the last withdrawal also signals its former recipient.
        List<Long> recipients = jdbc.sql("""
                WITH removed AS (
                    DELETE FROM social_notice n WHERE n.reply_id = :id AND kind = 'POST_COMMENT_REACTION'
                        AND NOT EXISTS (SELECT FROM social_comment_contributors(n)))
                SELECT user_id FROM social_notice WHERE reply_id = :id AND kind = 'POST_COMMENT_REACTION'
                """).param("id", message.messageId()).query((row, index) -> row.getLong(1)).list();

        NotificationReadEvent.signal(events, recipients);
    }
}
