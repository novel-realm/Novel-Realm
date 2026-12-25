package com.novelrealm.module.moderation.notice;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The messages of the log that wait to be sent. */
@Repository
@Transactional
class ModerationNoticeRepository {

    private final JdbcClient jdbc;

    ModerationNoticeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Marks the next message as sent, before it leaves, so that two servers never send it twice. The two minutes leave
     * time to undo the action; past a day, a message that never left says nothing useful any more, nor does the one of a
     * suspension the team lifted or replaced before it left.
     */
    Optional<ModerationNoticeProjection> claimAfter(long previous) {
        return jdbc.sql("""
                UPDATE moderation_action a SET mailed_at = now() FROM users u
                WHERE u.id = a.member_id AND a.id = (
                    SELECT due.id FROM moderation_action due JOIN users told ON told.id = due.member_id
                    WHERE due.id > ? AND due.message IS NOT NULL AND due.mailed_at IS NULL AND due.undone_at IS NULL
                        AND due.done_at BETWEEN now() - interval '1 day' AND now() - interval '2 minutes'
                        AND told.email IS NOT NULL
                        AND NOT (due.kind = 'SUSPENDED' AND EXISTS (SELECT 1 FROM member_suspension s
                            WHERE s.id = due.suspension_id AND s.lifted_at IS NOT NULL))
                    ORDER BY due.id LIMIT 1 FOR UPDATE OF due SKIP LOCKED)
                RETURNING a.id, u.email, u.pseudo, a.message
                """).param(previous).query(ModerationNoticeProjection.class).optional();
    }

    /** Leaves a message that did not go out to the next run. */
    void release(long id) {
        jdbc.sql("UPDATE moderation_action SET mailed_at = NULL WHERE id = ?").param(id).update();
    }
}
