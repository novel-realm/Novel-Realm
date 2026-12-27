package com.novelrealm.module.moderation.action;

import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.moderation.action.FormerStateProjection.RenamingProjection;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** Takes an action back: the message, the account and the reports return to what they were. */
@Service
@Transactional
class ModerationUndoService {

    private final JdbcClient jdbc;
    private final ModerationLogService log;
    private final MessageTakedownService messages;
    private final MemberSupervisionService members;
    private final MemberSuspensionService suspensions;
    private final CommunityReportService reports;

    ModerationUndoService(JdbcClient jdbc, ModerationLogService log, MessageTakedownService messages,
            MemberSupervisionService members, MemberSuspensionService suspensions, CommunityReportService reports) {
        this.jdbc = jdbc;
        this.log = log;
        this.messages = messages;
        this.members = members;
        this.suspensions = suspensions;
        this.reports = reports;
    }

    void undo(long actionId) {
        LoggedAction action = jdbc.sql("""
                SELECT member_id, target_kind, target_id, suspension_id, coalesce(before_state, '{}') AS before_state
                FROM moderation_action WHERE id = ? FOR UPDATE
                """).param(actionId).query((row, index) -> new LoggedAction(row.getLong("member_id"),
                        row.getString("target_kind"), row.getLong("target_id"), row.getObject("suspension_id", Long.class),
                        row.getString("before_state")))
                .optional().orElseThrow(() -> new ApiException(Platform.RESOURCE_NOT_FOUND));

        // Read after the lock, so that a second undo sees the first.
        if (log.line(actionId).filter(ModerationActionResponse::undoable).isEmpty()) {
            throw new ApiException(ModerationErrorKind.ACTION_NOT_UNDOABLE);
        }

        FormerStateProjection before = JsonMapper.shared().readValue(action.before(), FormerStateProjection.class);
        jdbc.sql("UPDATE moderation_action SET undone_at = now() WHERE id = ?").param(actionId).update();

        restoreMember(action, before);
        restoreMessage(action, before);
        reports.reopen(before.reports());
    }

    private void restoreMember(LoggedAction action, FormerStateProjection before) {
        RenamingProjection renaming = before.renaming();

        if (before.profile() != null) {
            members.restoreProfile(action.memberId(), before.profile());
        }

        if (renaming != null && renaming.given().equals(pseudo(action.memberId()))) {
            members.rename(action.memberId(), renaming.former());
        }

        if (action.suspensionId() != null) {
            withdraw(action.memberId(), action.suspensionId(), before.suspensionId());
        } else if (before.suspensionId() != null && suspensions.current(action.memberId()).isEmpty()) {
            standing(before.suspensionId()).ifPresent(suspensions::restore);
        }
    }

    private void restoreMessage(LoggedAction action, FormerStateProjection before) {
        if (action.targetKind() == null) {
            return;
        }

        Target kind = Target.valueOf(action.targetKind());

        if (before.hid()) {
            messages.restore(kind, action.targetId());
        }

        if (before.marked()) {
            messages.markSpoiler(kind, action.targetId(), false);
        }

        if (before.anchor() != null) {
            messages.restoreAnchor(action.targetId(), before.anchor());
        }
    }

    /** A suspension the team has lifted or replaced since no longer counts: the newer decision stands. */
    private void withdraw(long member, long suspension, @Nullable Long former) {
        boolean lifted = jdbc.sql("SELECT lifted_at IS NOT NULL FROM member_suspension WHERE id = ?").param(suspension)
                .query(Boolean.class).single();

        if (lifted) {
            return;
        }

        if (suspensions.current(member).filter(current -> current.id() == suspension).isPresent()) {
            suspensions.lift(member);
        }

        if (former != null) {
            standing(former).ifPresent(suspensions::restore);
        }
    }

    /** The suspension to go back to: when the action that decided it was undone as well, the one it had replaced. */
    private Optional<Long> standing(long suspension) {
        return jdbc.sql("""
                WITH RECURSIVE former(id, depth) AS (
                    SELECT CAST(? AS bigint), 0
                    UNION ALL
                    SELECT CAST(a.before_state ->> 'suspensionId' AS bigint), former.depth + 1
                    FROM former JOIN moderation_action a ON a.suspension_id = former.id AND a.undone_at IS NOT NULL)
                SELECT id FROM (SELECT id FROM former ORDER BY depth DESC LIMIT 1) last WHERE id IS NOT NULL
                """).param(suspension).query(Long.class).optional();
    }

    private String pseudo(long member) {
        return jdbc.sql("SELECT pseudo FROM users WHERE id = ?").param(member).query(String.class).single();
    }

    private record LoggedAction(long memberId, @Nullable String targetKind, long targetId, @Nullable Long suspensionId,
            String before) {}
}
