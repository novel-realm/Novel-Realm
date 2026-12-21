package com.novelrealm.module.notification.social;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;

import com.novelrealm.module.messaging.delivery.DirectActivityEvent;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;

@Component
class SocialNoticeListener {

    private static final String RETURNING = " RETURNING user_id AS recipient_id, id, seq, kind";
    private final JdbcClient jdbc;
    private final NotificationService bell;
    private final ApplicationEventPublisher events;

    SocialNoticeListener(JdbcClient jdbc, NotificationService bell, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.bell = bell;
        this.events = events;
    }

    @EventListener
    void followChanged(MemberFollowEvent event) {
        bell.lockForUser(event.recipientId());
        boolean accepted = event.kind() == FollowNoticeKind.FOLLOW_REQUEST_ACCEPTED;

        if (accepted) {
            jdbc.sql("DELETE FROM social_notice WHERE follow_id = ? AND kind = 'FOLLOW_REQUEST'")
                    .param(event.followId()).update();
            events.publishEvent(new NotificationReadEvent(event.actorId()));
        } else if (!claimWindow(event)) {
            return;
        }

        announce(jdbc.sql("""
                INSERT INTO social_notice(follow_id, user_id, actor_id, kind)
                SELECT ?, ?, ?, ? WHERE NOT social_hidden(?, ?) ON CONFLICT DO NOTHING
                """ + RETURNING).params(event.followId(), event.recipientId(), event.actorId(), event.kind().name(),
                        event.recipientId(), event.actorId()));
    }

    @Scheduled(cron = "0 25 4 * * *")
    void expireWindows() {
        jdbc.sql("DELETE FROM social_follow_alert WHERE sent_at <= now() - interval '24 hours'").update();
    }

    private boolean claimWindow(MemberFollowEvent event) {
        return jdbc.sql("""
                INSERT INTO social_follow_alert(user_id, actor_id, kind)
                SELECT ?, ?, ? WHERE NOT social_hidden(?, ?)
                ON CONFLICT (user_id, actor_id, kind) DO UPDATE SET sent_at = clock_timestamp()
                WHERE social_follow_alert.sent_at <= clock_timestamp() - interval '24 hours'
                """).params(event.recipientId(), event.actorId(), event.kind().name(), event.recipientId(), event.actorId()).update() > 0;
    }

    @EventListener
    void postChanged(PostActivityEvent event) {
        if (event.actorId() == event.recipientId()) {
            return;
        }

        bell.lockForUser(event.recipientId());
        jdbc.sql("""
                INSERT INTO social_notice(user_id, actor_id, post_id, reply_id, kind)
                SELECT ?, ?, ?, ?, ? WHERE NOT social_hidden(?, ?)
                ON CONFLICT (post_id) WHERE kind = 'POST_LIKE' AND NOT is_read AND NOT reminder
                DO UPDATE SET seq = nextval('notification_seq'), created_at = clock_timestamp(),
                    actor_id = excluded.actor_id
                """ + RETURNING).params(event.recipientId(), event.actorId(), event.postId()).param(event.replyId()).params(
                        event.replyId() == null ? "POST_LIKE" : "POST_REPLY", event.recipientId(), event.actorId())
                .query(SocialNoticeEvent.class).optional().ifPresent(notice -> {
                    if (event.replyId() == null) {
                        jdbc.sql("UPDATE social_reaction SET notice_id = ? WHERE post_id = ? AND user_id = ?")
                                .params(notice.id(), event.postId(), event.actorId()).update();
                    }

                    events.publishEvent(notice);
                });
    }

    @EventListener
    void directChanged(DirectActivityEvent event) {
        bell.lockForUser(event.recipientId());
        announce(jdbc.sql("""
                INSERT INTO social_notice(user_id, actor_id, conversation_id, message_id, kind)
                SELECT user_id, ?, conversation_id, ?, ? FROM dm_member
                WHERE user_id = ? AND conversation_id = ? AND NOT muted AND state = 'ACTIVE'
                ON CONFLICT (message_id) WHERE message_id IS NOT NULL DO UPDATE
                SET seq = excluded.seq, created_at = excluded.created_at, is_read = false, reminder = false
                WHERE social_notice.is_read OR social_notice.reminder
                """ + RETURNING).param(event.actorId()).param(event.messageId()).params(
                        event.messageId() == null ? "DM_ACCEPTED" : "DM_REACTION", event.recipientId(), event.conversationId()));
    }

    @EventListener
    void likeRemoved(PostActivityEvent.LikeRemoved event) {
        bell.lockForUser(event.recipientId());
        jdbc.sql("""
                DELETE FROM social_notice n WHERE n.user_id = ? AND n.id = ? AND n.kind = 'POST_LIKE'
                AND NOT EXISTS (SELECT 1 FROM social_reaction r WHERE r.notice_id = n.id)
                """).params(event.recipientId(), event.noticeId()).update();

        events.publishEvent(new NotificationReadEvent(event.recipientId()));
    }

    @EventListener
    void reactionRemoved(DirectActivityEvent.ReactionRemoved event) {
        bell.lockForUser(event.recipientId());
        int removed = jdbc.sql("DELETE FROM social_notice WHERE user_id = ? AND message_id = ? AND kind = 'DM_REACTION'")
                .params(event.recipientId(), event.messageId()).update();

        if (removed > 0) {
            events.publishEvent(new NotificationReadEvent(event.recipientId()));
        }
    }

    private void announce(JdbcClient.StatementSpec write) {
        write.query(SocialNoticeEvent.class).optional().ifPresent(events::publishEvent);
    }
}
