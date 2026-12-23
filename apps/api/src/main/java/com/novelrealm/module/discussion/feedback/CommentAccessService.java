package com.novelrealm.module.discussion.feedback;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.discussion.message.SourceKind;

/**
 * Who reaches a comment, under a chapter or on a passage: the two questions the database answers for every caller. Both
 * look at the author of the comment and at the one who opened its thread, and refuse a comment that is gone.
 */
@Service
public class CommentAccessService {

    private final JdbcClient jdbc;

    CommentAccessService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** What the discussion shows by itself: neither a block nor a mute of the reader stands in the way. */
    public boolean canRead(long reader, SourceKind kind, long comment) {
        return jdbc.sql("SELECT comment_can_read(?, ?, ?)").params(reader, kind.name(), comment)
                .query(Boolean.class).single();
    }

    /** What the reader does on purpose, a reply, a reaction or a report: a block alone refuses it. */
    public boolean canVisit(long reader, SourceKind kind, long comment) {
        return jdbc.sql("SELECT comment_can_visit(?, ?, ?)").params(reader, kind.name(), comment)
                .query(Boolean.class).single();
    }
}
