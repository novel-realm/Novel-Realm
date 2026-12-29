package com.novelrealm.module.notification.social;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.review.ReviewActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.ContributionReportedEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;
import com.novelrealm.module.social.follow.MemberRestrictionEvent;

@Component
class PublicationWithdrawalListener {

    private static final String REPLIES = """
            WHERE reply_id IN (SELECT CAST(:id AS bigint) UNION ALL
                SELECT id FROM social_reply WHERE parent_id = :id AND :children)
            """;

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    PublicationWithdrawalListener(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    /** Leaving a private audience also hides replies by other members under its posts. */
    @EventListener
    void followsSuperseded(MemberFollowEvent.Superseded event) {
        signal(jdbc.sql("""
                WITH removed AS (DELETE FROM social_notice WHERE follow_id IN (:follows) RETURNING user_id)
                SELECT user_id FROM removed
                UNION SELECT n.user_id FROM social_follow f JOIN social_preference s ON s.user_id = f.followed_id
                    JOIN social_post p ON p.author_id = f.followed_id
                    JOIN social_notice n ON n.post_id = p.id AND n.user_id = f.follower_id
                    WHERE f.id IN (:follows) AND s.private_profile AND (n.reply_id IS NOT NULL OR n.kind = 'POST_MENTION')
                """).param("follows", event.followIds()));
    }

    @EventListener
    void replyWithdrawn(PostActivityEvent.ReplyWithdrawn event) {
        signal(jdbc.sql("DELETE FROM social_notice " + REPLIES + """
                AND (CAST(:viewer AS bigint) IS NULL OR user_id = :viewer)
                RETURNING user_id
                """).param("id", event.replyId()).param("children", event.recipientId() != null).param("viewer", event.recipientId()));
    }

    @EventListener
    void replyVisibilityChanged(PostActivityEvent.ReplyVisibilityChanged event) {
        signal(jdbc.sql("SELECT user_id FROM social_notice " + REPLIES).param("id", event.replyId()).param("children", true));
    }

    @EventListener
    void postWithdrawn(PostActivityEvent.PostWithdrawn event) {
        signal(jdbc.sql("""
                DELETE FROM social_notice WHERE post_id = ? AND kind IN ('POST_LIKE', 'FOLLOWED_POST', 'FOLLOWED_REPLY', 'POST_MENTION')
                RETURNING user_id
                """).param(event.postId()));
    }

    @EventListener
    void reviewWithdrawn(ReviewActivityEvent.Withdrawn event) {
        signal(jdbc.sql("DELETE FROM social_notice WHERE review_id = ? RETURNING user_id").param(event.reviewId()));
    }

    @EventListener
    void postVisibilityChanged(PostActivityEvent.PostVisibilityChanged event) {
        signal(jdbc.sql("""
                SELECT DISTINCT user_id FROM social_notice WHERE post_id = :post
                    AND (kind IN ('FOLLOWED_POST', 'POST_MENTION', 'POST_LIKE') OR reply_id IS NOT NULL)
                    AND (CAST(:viewer AS bigint) IS NULL OR user_id = :viewer)
                """).param("post", event.postId()).param("viewer", event.viewer()));
    }

    @EventListener
    void audienceChanged(PostActivityEvent.AudienceChanged event) {
        signal(jdbc.sql("""
                SELECT DISTINCT n.user_id FROM social_notice n JOIN social_post p ON p.id = n.post_id
                WHERE p.author_id = ? AND (n.reply_id IS NOT NULL OR n.kind = 'POST_MENTION')
                    AND NOT EXISTS (SELECT FROM social_follow WHERE follower_id = n.user_id
                        AND followed_id = p.author_id AND status = 'FOLLOWING')
                """).param(event.authorId()));
    }

    @EventListener
    void restrictionChanged(MemberRestrictionEvent event) {
        boolean both = event.block() || jdbc.sql("""
                SELECT EXISTS (SELECT FROM social_notice n LEFT JOIN social_post p ON p.id = n.post_id
                    WHERE n.user_id = :member AND n.kind IN ('FOLLOWED_POST', 'FOLLOWED_REPLY', 'POST_MENTION')
                        AND (n.actor_id = :viewer OR p.author_id = :viewer))
                """).param("member", event.member()).param("viewer", event.viewer()).query(Boolean.class).single();

        NotificationReadEvent.signal(events, both ? List.of(event.viewer(), event.member()) : List.of(event.viewer()));
    }

    @EventListener
    void contributionReported(ContributionReportedEvent event) {
        events.publishEvent(new NotificationReadEvent(event.viewer()));
    }

    private void signal(JdbcClient.StatementSpec query) {
        NotificationReadEvent.signal(events, query.query((row, index) -> row.getLong(1)).list());
    }
}
