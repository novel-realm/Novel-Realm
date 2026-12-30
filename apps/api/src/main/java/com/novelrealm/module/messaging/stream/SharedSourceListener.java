package com.novelrealm.module.messaging.stream;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.delivery.DirectAlertEvent;
import com.novelrealm.module.passage.quote.QuoteMarkChangedEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;

/** The words sent beside a post or a quote are hidden with it, also in the previews a phone already shows. */
@Component
class SharedSourceListener {

    private static final String SHARES = """
            SELECT r.user_id, m.conversation_id, m.id,
                r.user_id <> m.sender_id AND greatest(r.read_id, r.alert_after_id) < m.id AS unread
            FROM dm_message m JOIN dm_member r ON r.conversation_id = m.conversation_id
            WHERE m.removed_at IS NULL AND NOT
            """ + MessagingAccessService.hiddenFrom("m", "r.user_id") + """
                AND r.state <> 'DECLINED'
                AND (CAST(:reader AS bigint) IS NULL OR r.user_id = :reader)
                AND\s""";
    private static final String BY_AUTHOR = "m.post_id IN (SELECT id FROM social_post WHERE author_id = :source)";

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    SharedSourceListener(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @EventListener
    void postChanged(PostActivityEvent.PostVisibilityChanged event) {
        refresh("m.post_id = :source", event.postId(), event.viewer());
    }

    @EventListener
    void postWithdrawn(PostActivityEvent.PostWithdrawn event) {
        refresh("m.post_id = :source", event.postId(), null);
    }

    @EventListener
    void quoteMarked(QuoteMarkChangedEvent event) {
        refresh("m.quote_id = :source", event.quoteId(), null);
    }

    /** A profile that turns private closes its posts to those who do not follow it. */
    @EventListener
    void audienceChanged(PostActivityEvent.AudienceChanged event) {
        refresh(BY_AUTHOR + " AND " + """
                NOT EXISTS (SELECT FROM social_follow WHERE follower_id = r.user_id AND followed_id = :source
                    AND status = 'FOLLOWING')""", event.authorId(), null);
    }

    @EventListener
    void followEnded(MemberFollowEvent.Superseded event) {
        jdbc.sql("""
                SELECT f.followed_id, f.follower_id FROM social_follow f
                JOIN social_preference s ON s.user_id = f.followed_id AND s.private_profile
                WHERE f.id IN (:follows)
                """).param("follows", event.followIds()).query((row, index) -> Map.entry(row.getLong(1), row.getLong(2)))
                .list().forEach(follow -> refresh(BY_AUTHOR, follow.getKey(), follow.getValue()));
    }

    private void refresh(String shared, long source, @Nullable Long reader) {
        record Share(long member, long conversation, long message, boolean unread) {}

        var shares = jdbc.sql(SHARES + shared).param("source", source).param("reader", reader)
                .query((row, index) -> new Share(row.getLong(1), row.getLong(2), row.getLong(3), row.getBoolean(4))).list();

        shares.forEach(share -> events.publishEvent(new MessagingEvent(share.member(), share.conversation(),
                share.message(), MessagingEvent.EventKind.UPDATED, null)));
        shares.stream().filter(Share::unread).map(Share::member).distinct()
                .forEach(member -> events.publishEvent(new DirectAlertEvent(member)));
    }
}
