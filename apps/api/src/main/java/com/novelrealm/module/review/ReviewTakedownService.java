package com.novelrealm.module.review;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;

/**
 * Hides the text of a review in the name of the team, and brings it back. The rating stays, and so does the post that
 * shares the review, which reads its text live.
 */
@Service
@Transactional
public class ReviewTakedownService {

    private final JdbcClient jdbc;
    private final UserDirectoryService members;
    private final ApplicationEventPublisher events;

    ReviewTakedownService(JdbcClient jdbc, UserDirectoryService members, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.members = members;
        this.events = events;
    }

    /** Whether it was shown and is now hidden. */
    public boolean hide(long id) {
        lockAuthor(id);

        return jdbc.sql("""
                UPDATE review SET hidden_body = body, hidden_at = now(), body = NULL WHERE id = ? AND body IS NOT NULL
                """).param(id).update() > 0;
    }

    public boolean markSpoiler(long id, boolean spoiler) {
        lockAuthor(id);

        boolean changed = jdbc.sql("""
                UPDATE review SET moderator_spoiler = :spoiler WHERE id = :id AND moderator_spoiler <> :spoiler
                """).param("id", id).param("spoiler", spoiler).update() > 0;

        if (changed) {
            events.publishEvent(new ReviewActivityEvent.MarkChanged(id));
        }

        return changed;
    }

    public void restore(long id) {
        lockAuthor(id);
        jdbc.sql("""
                UPDATE review SET body = hidden_body, hidden_body = NULL, hidden_at = NULL WHERE id = ? AND hidden_at IS NOT NULL
                """).param(id).update();
    }

    /** Waits for a revision under way, which writes the whole row, before touching it. */
    private void lockAuthor(long id) {
        jdbc.sql("SELECT user_id FROM review WHERE id = ?").param(id).query(Long.class).optional()
                .ifPresent(members::lockIdentity);
    }
}
