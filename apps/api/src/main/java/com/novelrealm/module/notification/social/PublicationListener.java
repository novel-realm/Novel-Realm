package com.novelrealm.module.notification.social;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.module.notification.bell.NotificationService;
import com.novelrealm.module.notification.read.NotificationReadEvent;
import com.novelrealm.module.review.ReviewActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;
import com.novelrealm.module.social.follow.MemberFollowEvent;

@Component
class PublicationListener {

    private static final int REVIEW_LOCK = 0x72767773;
    private static final Logger log = LoggerFactory.getLogger(PublicationListener.class);

    // Lock the accounts before their content and follows, the order in which a departing member releases them.
    private enum Source {
        POST("""
            SELECT p.author_id AS actor, p.id AS post, NULL::bigint AS reply, p.review_id AS review, p.published_at
            FROM users u JOIN social_post p ON p.author_id = u.id
            WHERE p.id = :id AND p.deleted_at IS NULL AND u.deleted_at IS NULL
            FOR KEY SHARE OF u FOR SHARE OF p
            """),
        REPLY("""
            SELECT r.author_id AS actor, p.id AS post, r.id AS reply, NULL::bigint AS review, r.published_at
            FROM users u CROSS JOIN users owner
            JOIN social_post p ON p.author_id = owner.id JOIN social_reply r ON r.post_id = p.id
            WHERE r.id = :id AND r.deleted_at IS NULL AND r.author_id = u.id AND p.deleted_at IS NULL AND u.deleted_at IS NULL AND owner.deleted_at IS NULL
            FOR KEY SHARE OF u, owner FOR SHARE OF p, r
            """),
        REVIEW("""
            SELECT v.user_id AS actor, NULL::bigint AS post, NULL::bigint AS reply, v.id AS review,
                   v.created_at AT TIME ZONE 'UTC' AS published_at
            FROM users u JOIN review v ON v.user_id = u.id
            WHERE v.id = :id AND u.deleted_at IS NULL AND NOT EXISTS (SELECT FROM social_post WHERE review_id = v.id)
            FOR KEY SHARE OF u FOR SHARE OF v
            """);

        private final String query;

        Source(String source) {
            query = ANNOUNCE.formatted(source);
        }
    }

    private static final String SELECTED = """
            CASE WHEN s.reply IS NOT NULL THEN f.alerts = 'POSTS_AND_REPLIES'
                 WHEN s.post IS NULL THEN f.alerts = 'REVIEWS'
                 ELSE f.alerts IN ('POSTS', 'POSTS_AND_REPLIES') OR (f.alerts = 'REVIEWS' AND s.review IS NOT NULL) END
            """;

    // Repoint an earlier review without changing its receipt or seq. Acquire the bell locks in member order before nextval.
    private static final String ANNOUNCE = """
            WITH source AS MATERIALIZED (%s), informed AS (
                SELECT unnest(:notified) AS member
                UNION ALL
                SELECT n.user_id FROM source s JOIN social_notice n ON n.post_id = s.post
                WHERE s.reply IS NULL AND n.kind = 'POST_MENTION'
            ), superseded AS (
                DELETE FROM social_notice n USING source s
                WHERE s.post IS NOT NULL AND n.review_id = s.review AND n.user_id IN (SELECT member FROM informed)
                RETURNING n.user_id, n.id, n.seq, n.kind
            ), shared AS (
                UPDATE social_notice n SET post_id = s.post, review_id = NULL FROM source s
                WHERE s.post IS NOT NULL AND n.review_id = s.review AND n.user_id NOT IN (SELECT member FROM informed)
                RETURNING n.user_id
            ), audience AS MATERIALIZED (
                SELECT f.follower_id AS recipient, f.id AS subscription, s.*
                FROM source s CROSS JOIN users u
                JOIN social_follow f ON f.follower_id = u.id AND f.followed_id = s.actor
                WHERE f.status = 'FOLLOWING' AND u.deleted_at IS NULL AND f.alerts_since <= s.published_at
                    AND (""" + SELECTED + """
                    )
                    AND f.follower_id NOT IN (SELECT member FROM informed)
                    AND NOT EXISTS (SELECT FROM shared WHERE user_id = f.follower_id)
                    AND social_publication_visible(f.follower_id, s.actor, s.post, s.reply, s.review)
                ORDER BY f.follower_id FOR KEY SHARE OF u FOR SHARE OF f
            ), locked AS MATERIALIZED (
                SELECT a.*, pg_advisory_xact_lock(:bell, recipient::bit(32)::integer)
                FROM audience a ORDER BY recipient
            ), added AS (
                INSERT INTO social_notice(user_id, actor_id, follow_id, post_id, reply_id, review_id, kind, created_at)
                SELECT recipient, actor, subscription, post, reply, CASE WHEN post IS NULL THEN review END,
                    CASE WHEN reply IS NULL THEN 'FOLLOWED_POST' ELSE 'FOLLOWED_REPLY' END, published_at
                FROM locked ON CONFLICT DO NOTHING RETURNING user_id, id, seq, kind
            )
            SELECT *, false AS withdrawn FROM added UNION ALL SELECT *, true FROM superseded
            """;

    private final Executor executor;
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;

    PublicationListener(@Qualifier(PublicationConfig.EXECUTOR) Executor executor, JdbcClient jdbc,
            TransactionTemplate transactions, ApplicationEventPublisher events) {
        this.executor = executor;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.events = events;
    }

    /** Keep excluded rows in the bell as silent reminders, including after the member raises the level again. */
    @EventListener
    void alertsChanged(MemberFollowEvent.AlertsChanged event) {
        var readers = jdbc.sql("""
                WITH source AS (
                    SELECT n.id, n.follow_id, n.reply_id AS reply, n.post_id AS post, coalesce(n.review_id, p.review_id) AS review
                    FROM social_notice n LEFT JOIN social_post p ON p.id = n.post_id
                    WHERE n.follow_id = :follow AND n.kind IN ('FOLLOWED_POST', 'FOLLOWED_REPLY') AND NOT n.is_read AND NOT n.reminder
                )
                UPDATE social_notice n SET reminder = true FROM source s JOIN social_follow f ON f.id = s.follow_id
                WHERE n.id = s.id AND n.follow_id = f.id AND NOT n.is_read AND NOT (""" + SELECTED + """
                )
                RETURNING n.user_id
                """).param("follow", event.followId()).query((row, index) -> row.getLong(1)).list();

        NotificationReadEvent.signal(events, readers);
    }

    @TransactionalEventListener
    void published(PostActivityEvent.Published event) {
        Long reply = event.replyId();

        enqueue(reply == null ? Source.POST : Source.REPLY, reply == null ? event.postId() : reply, event.notified());
    }

    @TransactionalEventListener
    void reviewed(ReviewActivityEvent.Created event) {
        enqueue(Source.REVIEW, event.reviewId(), Set.of());
    }

    private void enqueue(Source source, long id, Set<Long> notified) {
        executor.execute(() -> {
            try {
                transactions.executeWithoutResult(status -> announce(source, id, notified));
            } catch (RuntimeException failure) {
                log.error("Failed to notify followers of publication {}", id, failure);
            }
        });
    }

    // Different workers can announce a review and its share concurrently. Take the lock before the receipt query
    // so its snapshot includes the previous worker's commit, whichever worker arrived first.
    private void lockReview(Source source, long id) {
        if (source == Source.REPLY) {
            return;
        }

        String review = source == Source.POST
                ? "SELECT review_id FROM social_post WHERE id = :id AND review_id IS NOT NULL"
                : "SELECT CAST(:id AS bigint) AS review_id";
        jdbc.sql("SELECT pg_advisory_xact_lock(:namespace, review_id::bit(32)::integer) FROM (" + review + ") target")
                .param("namespace", REVIEW_LOCK).param("id", id).query().listOfRows();
    }

    private void announce(Source source, long id, Set<Long> notified) {
        lockReview(source, id);
        var notices = new ArrayList<SocialNoticeEvent>();

        jdbc.sql(source.query).param("id", id)
                .param("notified", notified.toArray(Long[]::new)).param("bell", NotificationService.BELL_LOCK)
                .query(row -> {
                    long member = row.getLong("user_id");

                    if (row.getBoolean("withdrawn")) {
                        events.publishEvent(new NotificationReadEvent(member));
                    } else {
                        notices.add(new SocialNoticeEvent(member, row.getLong("id"), row.getLong("seq"), row.getString("kind")));
                    }
                });

        if (!notices.isEmpty()) {
            events.publishEvent(new SocialNoticeEvent.Publication(notices));
        }
    }
}
