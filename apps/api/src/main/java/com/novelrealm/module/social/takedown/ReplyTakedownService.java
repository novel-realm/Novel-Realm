package com.novelrealm.module.social.takedown;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.social.feed.PostActivityEvent;

/** Hides a reply of the feed in the name of the team, and brings it back. Its author alone reads it meanwhile. */
@Service
@Transactional
public class ReplyTakedownService {

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    ReplyTakedownService(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    /** Whether it was shown and is now hidden. */
    public boolean hide(long id) {
        return change(id, "UPDATE social_reply SET hidden_at = now() WHERE id = ? AND hidden_at IS NULL");
    }

    public void restore(long id) {
        change(id, "UPDATE social_reply SET hidden_at = NULL WHERE id = ? AND hidden_at IS NOT NULL");
    }

    private boolean change(long id, String update) {
        if (jdbc.sql(update).param(id).update() == 0) {
            return false;
        }

        events.publishEvent(new PostActivityEvent.ReplyVisibilityChanged(id));

        return true;
    }
}
