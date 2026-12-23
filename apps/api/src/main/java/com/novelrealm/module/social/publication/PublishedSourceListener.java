package com.novelrealm.module.social.publication;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.passage.quote.QuoteDeletedEvent;
import com.novelrealm.module.review.ReviewDeletedEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;

/**
 * A quote or a review deleted takes the post it was published in with it, by a trigger of the database, which tells
 * nobody: the bell of the author hears here that the likes go. A post with words of its own stays, and its likes too.
 */
@Component
class PublishedSourceListener {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    PublishedSourceListener(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @EventListener
    void quoteDeleted(QuoteDeletedEvent event) {
        withdrawn("quote_id", event.ownerId(), event.quoteId());
    }

    @EventListener
    void reviewDeleted(ReviewDeletedEvent event) {
        withdrawn("review_id", event.ownerId(), event.reviewId());
    }

    private void withdrawn(String column, long author, long source) {
        jdbc.sql("SELECT id FROM social_post WHERE author_id = ? AND deleted_at IS NULL AND nullif(btrim(body), '') IS NULL AND "
                + column + " = ?").params(author, source).query(Long.class).list()
                .forEach(post -> events.publishEvent(new PostActivityEvent.PostWithdrawn(author, post)));
    }
}
