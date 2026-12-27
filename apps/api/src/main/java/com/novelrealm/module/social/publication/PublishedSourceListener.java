package com.novelrealm.module.social.publication;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.novelrealm.module.passage.quote.QuoteDeletedEvent;
import com.novelrealm.module.review.ReviewActivityEvent;
import com.novelrealm.module.social.feed.PostActivityEvent;

/** A surviving caption keeps its notices. Otherwise notify recipients before the source deletion cascades. */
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
    void reviewDeleted(ReviewActivityEvent.Withdrawn event) {
        withdrawn("review_id", event.ownerId(), event.reviewId());
    }

    @EventListener
    void quoteMarked(QuoteDeletedEvent.MarkChanged event) {
        marked("quote_id", event.quoteId());
    }

    @EventListener
    void reviewMarked(ReviewActivityEvent.MarkChanged event) {
        marked("review_id", event.reviewId());
    }

    private void marked(String column, long source) {
        jdbc.sql("SELECT id FROM social_post WHERE deleted_at IS NULL AND " + column + " = ?").param(source).query(Long.class)
                .optional().ifPresent(post -> events.publishEvent(new PostActivityEvent.PostVisibilityChanged(post, null)));
    }

    private void withdrawn(String column, long author, long source) {
        jdbc.sql("SELECT id FROM social_post WHERE author_id = ? AND deleted_at IS NULL AND nullif(btrim(body), '') IS NULL AND "
                + column + " = ?").params(author, source).query(Long.class).list()
                .forEach(post -> events.publishEvent(new PostActivityEvent.PostWithdrawn(post)));
    }
}
