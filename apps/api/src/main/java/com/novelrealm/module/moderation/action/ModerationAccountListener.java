package com.novelrealm.module.moderation.action;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;

/**
 * Erases what the team keeps of a member who closes their account: their former profile, their pseudos, what they were
 * told, and their suspensions, as nobody can sign in to the account. The row of the account stays, so nothing cascades.
 */
@Component
class ModerationAccountListener {

    private final JdbcClient jdbc;

    ModerationAccountListener(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        jdbc.sql("""
                UPDATE moderation_action SET before_state = NULL, message = NULL,
                    detail = CASE WHEN kind <> 'RENAMED' THEN detail END
                WHERE member_id = ?
                """).param(event.userId()).update();

        jdbc.sql("DELETE FROM member_suspension WHERE user_id = ?").param(event.userId()).update();
    }
}
