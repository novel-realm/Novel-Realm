package com.novelrealm.module.moderation.action;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.account.supervision.MemberSupervisionService;

/**
 * Forgets what the team replaced: the former pseudo of a member after seven days, their cleared biography and pictures
 * after thirty. The action can no longer be undone from then on.
 */
@Component
class FormerStateJob {

    private static final Logger log = LoggerFactory.getLogger(FormerStateJob.class);

    private final JdbcClient jdbc;
    private final MemberSupervisionService members;

    FormerStateJob(JdbcClient jdbc, MemberSupervisionService members) {
        this.jdbc = jdbc;
        this.members = members;
    }

    @Scheduled(cron = "0 10 4 * * *")
    @Transactional
    public void forget() {
        int pseudos = forgetPseudos();
        int profiles = forgetProfiles();

        log.info("Former states: {} pseudos and {} profiles forgotten.", pseudos, profiles);
    }

    /** An undone rename too: the former pseudo may be a password, and its undo no longer needs it. */
    private int forgetPseudos() {
        return jdbc.sql("""
                UPDATE moderation_action SET before_state = before_state - 'renaming'
                WHERE kind = 'RENAMED' AND done_at < now() - interval '7 days' AND (before_state ->> 'renaming') IS NOT NULL
                """).update();
    }

    /** An undone clearing too: what the member had filled again since was not put back. */
    private int forgetProfiles() {
        List<String> forgotten = jdbc.sql("""
                WITH due AS (
                    SELECT id, before_state ->> 'profile' AS profile FROM moderation_action
                    WHERE kind = 'CLEARED_PROFILE' AND done_at < now() - interval '30 days'
                        AND (before_state ->> 'profile') IS NOT NULL
                    FOR UPDATE SKIP LOCKED)
                UPDATE moderation_action a SET before_state = a.before_state - 'profile' FROM due
                WHERE a.id = due.id RETURNING due.profile
                """).query((row, index) -> row.getString("profile")).list();

        forgotten.stream().map(profile -> JsonMapper.shared().readValue(profile, ClearedProfileProjection.class))
                .forEach(members::forgetProfile);

        return forgotten.size();
    }
}
