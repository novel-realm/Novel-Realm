package com.novelrealm.module.notification.social;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.messaging.delivery.DirectActivityEvent;
import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;

@Component
class SocialNoticeListener {

    private static final String RETURNING = " RETURNING user_id AS recipient_id, id, seq, kind";

    private static final String COMMENT_REACTIONS = """
            n.kind = 'POST_COMMENT_REACTION' AND n.reply_id IN (
                SELECT source_id FROM comment_reaction WHERE source_kind = 'POST_COMMENT' AND user_id = :user
                UNION SELECT source_id FROM comment_vote WHERE source_kind = 'POST_COMMENT' AND user_id = :user AND value > 0)
            """;

    /** Keep live replies to the post and groups to which others still contribute. */
    private static final String ACTED_ALONE = """
            DELETE FROM social_notice n WHERE (n.actor_id = :user AND n.kind NOT IN ('POST_REPLY', 'POST_LIKE', 'POST_COMMENT_REACTION'))
                OR (n.kind = 'FOLLOWED_REPLY' AND n.post_id IN (SELECT id FROM social_post WHERE author_id = :user))
                OR (""" + COMMENT_REACTIONS + """
                    AND NOT EXISTS (SELECT FROM social_comment_contributors(n)))
                OR (n.kind = 'POST_LIKE' AND n.id IN (SELECT notice_id FROM social_reaction WHERE user_id = :user)
                    AND NOT EXISTS (SELECT 1 FROM social_reaction r JOIN users u ON u.id = r.user_id
                        WHERE r.notice_id = n.id AND u.deleted_at IS NULL))
            """;
    private static final String TOLD_OF = """
            SELECT user_id FROM social_notice WHERE actor_id = :user
            UNION SELECT n.user_id FROM social_notice n JOIN social_post p ON p.id = n.post_id
                WHERE n.kind = 'FOLLOWED_REPLY' AND p.author_id = :user
            UNION SELECT n.user_id FROM social_notice n WHERE (""" + COMMENT_REACTIONS + """
                )
            UNION SELECT n.user_id FROM social_reaction r JOIN social_notice n ON n.id = r.notice_id WHERE r.user_id = :user
            """;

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

        if (event.kind() != FollowNoticeKind.FOLLOW_REQUEST_ACCEPTED && !claimWindow(event)) {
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
                INSERT INTO social_notice(user_id, actor_id, post_id, kind)
                SELECT ?, ?, ?, 'POST_LIKE' WHERE NOT social_hidden(?, ?)
                ON CONFLICT (post_id) WHERE kind = 'POST_LIKE' AND NOT is_read AND NOT reminder
                DO UPDATE SET seq = nextval('notification_seq'), created_at = clock_timestamp(),
                    actor_id = excluded.actor_id
                """ + RETURNING).params(event.recipientId(), event.actorId(), event.postId(), event.recipientId(), event.actorId())
                .query(SocialNoticeEvent.class).optional().ifPresent(notice -> {
                    jdbc.sql("UPDATE social_reaction SET notice_id = ? WHERE post_id = ? AND user_id = ?")
                            .params(notice.id(), event.postId(), event.actorId()).update();

                    events.publishEvent(notice);
                });
    }

    /** First: the follows this account leaves take their lines along, and nothing would tell whose bell held them. */
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @EventListener
    void accountDeleted(AccountDeletedEvent event) {
        long user = event.userId();
        jdbc.sql("DELETE FROM social_notice WHERE user_id = ?").param(user).update();
        List<Long> told = jdbc.sql(TOLD_OF).param("user", user).query((row, index) -> row.getLong(1)).list();

        jdbc.sql(ACTED_ALONE).param("user", user).update();
        NotificationReadEvent.signal(events, told);
    }

    /** The lines of a conversation follow what the member still sees of it, muted or not. */
    @EventListener
    void directNoticesChanged(DirectActivityEvent.NoticesChanged event) {
        NotificationReadEvent.signal(events, jdbc.sql("SELECT DISTINCT user_id FROM social_notice WHERE user_id = ? AND conversation_id = ?")
                .params(event.recipientId(), event.conversationId()).query((row, index) -> row.getLong(1)).list());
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

        NotificationReadEvent.signal(events, List.of(event.recipientId()));
    }

    @EventListener
    void reactionRemoved(DirectActivityEvent.ReactionRemoved event) {
        bell.lockForUser(event.recipientId());
        NotificationReadEvent.signal(events, jdbc.sql("DELETE FROM social_notice WHERE user_id = ? AND kind = 'DM_REACTION' AND message_id = ? RETURNING user_id")
                .params(event.recipientId(), event.messageId()).query((row, index) -> row.getLong(1)).list());
    }

    private void announce(JdbcClient.StatementSpec write) {
        write.query(SocialNoticeEvent.class).optional().ifPresent(events::publishEvent);
    }
}
