package com.novelrealm.module.notification.social;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.social.feed.PostActivityEvent.MentionsChanged;

@Component
class PostMentionListener {

    private final JdbcClient jdbc;
    private final NotificationService bell;
    private final ApplicationEventPublisher events;

    PostMentionListener(JdbcClient jdbc, NotificationService bell, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.bell = bell;
        this.events = events;
    }

    @EventListener
    void mentionsChanged(MentionsChanged change) {
        if (!change.removed().isEmpty()) {
            NotificationReadEvent.signal(events, jdbc.sql("""
                    DELETE FROM social_notice WHERE post_id = :post AND kind = 'POST_MENTION' AND user_id IN (:members)
                    RETURNING user_id
                    """).param("post", change.postId()).param("members", change.removed()).query((row, index) -> row.getLong(1)).list());
        }

        change.added().stream().sorted().forEach(member -> notify(change, member));
    }

    /** A later mention replaces an earlier follower alert. Its new sequence invalidates pending deliveries. */
    private void notify(MentionsChanged change, long member) {
        bell.lockForUser(member);
        jdbc.sql("""
                WITH previous AS (
                    DELETE FROM social_notice WHERE user_id = :member
                        AND review_id = (SELECT review_id FROM social_post WHERE id = :post)
                )
                INSERT INTO social_notice(user_id, actor_id, post_id, kind)
                SELECT :member, :author, :post, 'POST_MENTION'
                WHERE social_publication_visible(:member, :author, :post, NULL, NULL)
                ON CONFLICT (post_id, user_id) WHERE kind IN ('FOLLOWED_POST', 'POST_MENTION')
                DO UPDATE SET kind = excluded.kind, follow_id = NULL, is_read = false, reminder = false,
                    seq = excluded.seq, created_at = excluded.created_at
                WHERE social_notice.kind = 'FOLLOWED_POST'
                RETURNING user_id AS recipient_id, id, seq, kind
                """).param("member", member).param("author", change.authorId()).param("post", change.postId())
                .query(SocialNoticeEvent.class).optional().ifPresent(events::publishEvent);
    }
}
