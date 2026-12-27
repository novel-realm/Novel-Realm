package com.novelrealm.module.discussion.takedown;

import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.discussion.live.DiscussionChangedEvent;
import com.novelrealm.module.discussion.message.MessageDeletedEvent;
import com.novelrealm.module.discussion.message.SourceKind;

/**
 * Hides a chapter comment in the name of the team, and brings it back. Its row keeps its words and what they drew, which
 * every reader leaves out with a deleted comment.
 */
@Service
@Transactional
public class ChapterCommentTakedownService {

    private final JdbcClient jdbc;
    private final UserDirectoryService members;
    private final ApplicationEventPublisher events;

    ChapterCommentTakedownService(JdbcClient jdbc, UserDirectoryService members, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.members = members;
        this.events = events;
    }

    /** Whether it was shown and is now hidden. */
    public boolean hide(long id) {
        lockAuthor(id);
        Optional<Long> chapter = jdbc.sql("""
                UPDATE chapter_comment SET deleted_at = now(), hidden_at = now()
                WHERE id = ? AND deleted_at IS NULL RETURNING chapter_id
                """).param(id).query(Long.class).optional();
        chapter.ifPresent(changed -> publishVisibility(id, changed));

        return chapter.isPresent();
    }

    public boolean markSpoiler(long id, boolean spoiler) {
        lockAuthor(id);
        Optional<Long> chapter = jdbc.sql("""
                UPDATE chapter_comment SET moderator_spoiler = :spoiler
                WHERE id = :id AND moderator_spoiler <> :spoiler AND (deleted_at IS NULL OR hidden_at IS NOT NULL)
                RETURNING chapter_id
                """).param("id", id).param("spoiler", spoiler).query(Long.class).optional();
        chapter.ifPresent(changed -> publishVisibility(id, changed));

        return chapter.isPresent();
    }

    public void restore(long id) {
        lockAuthor(id);
        jdbc.sql("""
                UPDATE chapter_comment SET deleted_at = NULL, hidden_at = NULL
                WHERE id = ? AND hidden_at IS NOT NULL RETURNING chapter_id
                """).param(id).query(Long.class).optional().ifPresent(chapter -> publishVisibility(id, chapter));
    }

    /** Waits for an edit or a withdrawal under way, which writes the whole row, before touching it. */
    private void lockAuthor(long id) {
        jdbc.sql("SELECT user_id FROM chapter_comment WHERE id = ?").param(id).query(Long.class).optional()
                .ifPresent(members::lockIdentity);
    }

    private void publishVisibility(long id, long chapter) {
        events.publishEvent(new MessageDeletedEvent.VisibilityChanged(SourceKind.CHAPTER_COMMENT, id));
        events.publishEvent(new DiscussionChangedEvent(chapter, SourceKind.CHAPTER_COMMENT));
    }
}
