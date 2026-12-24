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
import com.novelrealm.module.social.follow.ContributionReportedEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent.FollowNoticeKind;
import com.novelrealm.module.social.follow.MemberRestrictionEvent;

@Component
class SocialNoticeListener {

    private static final String RETURNING = " RETURNING user_id AS recipient_id, id, seq, kind";

    /**
     * Every line about a former member goes, but for a reply that still stands under its post and for likes others share.
     */
    private static final String ACTED_ALONE = """
            DELETE FROM social_notice n WHERE (n.actor_id = :user AND n.kind NOT IN ('POST_REPLY', 'POST_LIKE'))
                OR (n.kind = 'POST_LIKE' AND n.id IN (SELECT notice_id FROM social_reaction WHERE user_id = :user)
                    AND NOT EXISTS (SELECT 1 FROM social_reaction r JOIN users u ON u.id = r.user_id
                        WHERE r.notice_id = n.id AND u.deleted_at IS NULL))
            """;
    private static final String TOLD_OF = """
            SELECT user_id FROM social_notice WHERE actor_id = :user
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
    void followsSuperseded(MemberFollowEvent.Superseded event) {
        signal(jdbc.sql("DELETE FROM social_notice WHERE follow_id IN (:follows) RETURNING user_id")
                .param("follows", event.followIds()).query((row, index) -> row.getLong(1)).list());
    }

    @EventListener
    void replyWithdrawn(PostActivityEvent.ReplyWithdrawn event) {
        withdraw(event.recipientId(), "reply_id = ?", event.replyId());
    }

    @EventListener
    void replyVisibilityChanged(PostActivityEvent.ReplyVisibilityChanged event) {
        signal(jdbc.sql("SELECT user_id FROM social_notice WHERE reply_id = ?").param(event.replyId())
                .query((row, index) -> row.getLong(1)).list());
    }

    @EventListener
    void postWithdrawn(PostActivityEvent.PostWithdrawn event) {
        withdraw(event.recipientId(), "kind = 'POST_LIKE' AND post_id = ?", event.postId());
    }

    /** Nothing is deleted: the lines come back with the restriction lifted. */
    @EventListener
    void restrictionChanged(MemberRestrictionEvent event) {
        signal(event.block() ? List.of(event.viewer(), event.member()) : List.of(event.viewer()));
    }

    /** The lines about the comment reported, or its thread, leave the bell of the member who reported it. */
    @EventListener
    void contributionReported(ContributionReportedEvent event) {
        signal(List.of(event.viewer()));
    }

    /** First: the follows this account leaves take their lines along, and nothing would tell whose bell held them. */
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @EventListener
    void accountDeleted(AccountDeletedEvent event) {
        long user = event.userId();
        jdbc.sql("DELETE FROM social_notice WHERE user_id = ?").param(user).update();
        List<Long> told = jdbc.sql(TOLD_OF).param("user", user).query((row, index) -> row.getLong(1)).list();

        jdbc.sql(ACTED_ALONE).param("user", user).update();
        signal(told);
    }

    /** The lines of a conversation follow what the member still sees of it, muted or not. */
    @EventListener
    void directNoticesChanged(DirectActivityEvent.NoticesChanged event) {
        signal(jdbc.sql("SELECT DISTINCT user_id FROM social_notice WHERE user_id = ? AND conversation_id = ?")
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

        signal(List.of(event.recipientId()));
    }

    @EventListener
    void reactionRemoved(DirectActivityEvent.ReactionRemoved event) {
        withdraw(event.recipientId(), "kind = 'DM_REACTION' AND message_id = ?", event.messageId());
    }

    private void withdraw(long recipient, String lines, long about) {
        bell.lockForUser(recipient);
        int removed = jdbc.sql("DELETE FROM social_notice WHERE user_id = ? AND " + lines).params(recipient, about).update();

        if (removed > 0) {
            signal(List.of(recipient));
        }
    }

    /** One signal for each member, however many of their lines moved. */
    private void signal(List<Long> members) {
        members.stream().distinct().forEach(member -> events.publishEvent(new NotificationReadEvent(member)));
    }

    private void announce(JdbcClient.StatementSpec write) {
        write.query(SocialNoticeEvent.class).optional().ifPresent(events::publishEvent);
    }
}
