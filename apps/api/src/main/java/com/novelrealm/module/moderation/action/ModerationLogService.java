package com.novelrealm.module.moderation.action;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.moderation.action.DoneActionProjection.TargetProjection;
import com.novelrealm.module.moderation.action.ModerationActionResponse.ActionMailResponse;

/** Writes the log of the team, and reads it. */
@Service
@Transactional(readOnly = true)
public class ModerationLogService {

    private static final int MAX_PAGE_SIZE = 100;

    /**
     * Nothing is left to put back for an account that is gone, nor once {@link FormerStateJob} forgot what was replaced. An
     * anchor or a profile replaced again since waits for the newer action to be undone, whose decision still stands.
     */
    private static final String LINE = """
            SELECT a.id, a.kind, a.member_id, u.pseudo, a.reason_code, a.detail, s.started_at, s.ends_at,
                admin.pseudo AS admin, a.done_at, a.undone_at, a.message, a.mailed_at,
                a.mailed_at IS NULL AND a.undone_at IS NULL AND a.done_at > now() - interval '1 day'
                    AND NOT (a.kind = 'SUSPENDED' AND s.lifted_at IS NOT NULL) AS mail_waiting,
                a.undone_at IS NULL AND u.deleted_at IS NULL AND CASE a.kind
                    WHEN 'RESET_PASSWORD' THEN false
                    WHEN 'CLEARED_PROFILE' THEN (a.before_state ->> 'profile') IS NOT NULL AND newer.id IS NULL
                    WHEN 'HID_UNTIL_CHAPTER' THEN newer.id IS NULL
                    WHEN 'RENAMED' THEN (a.before_state ->> 'renaming') IS NOT NULL
                    ELSE true END AS undoable
            FROM moderation_action a JOIN users u ON u.id = a.member_id
            LEFT JOIN users admin ON admin.id = a.admin_id AND admin.deleted_at IS NULL
            LEFT JOIN member_suspension s ON s.id = a.suspension_id
            LEFT JOIN LATERAL (
                SELECT n.id FROM moderation_action n
                WHERE a.kind IN ('CLEARED_PROFILE', 'HID_UNTIL_CHAPTER') AND n.member_id = a.member_id AND n.id > a.id
                    AND n.kind = a.kind AND n.target_id = a.target_id AND n.undone_at IS NULL LIMIT 1) newer ON true
            """;

    private final JdbcClient jdbc;

    ModerationLogService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public ModerationActionResponse write(DoneActionProjection action) {
        TargetProjection target = action.target();
        ReportReason reason = action.reason();
        long id = jdbc.sql("""
                INSERT INTO moderation_action(kind, member_id, admin_id, target_kind, target_id, reason_code, detail,
                    before_state, suspension_id, message)
                VALUES (:kind, :member, :admin, :targetKind, :target, :reason, left(:detail, 255),
                    CAST(:before AS jsonb), :suspension, :message) RETURNING id
                """).param("kind", action.kind().name()).param("member", action.memberId()).param("admin", action.adminId())
                .param("targetKind", target == null ? null : target.kind().name())
                .param("target", target == null ? null : target.id())
                .param("reason", reason == null ? null : reason.name()).param("detail", action.detail())
                .param("before", JsonMapper.shared().writeValueAsString(action.before()))
                .param("suspension", action.suspensionId()).param("message", action.message())
                .query(Long.class).single();

        return line(id).orElseThrow();
    }

    ModerationActionPageResponse actions(@Nullable Long memberId, int page, int size) {
        int shown = Math.clamp(size, 1, MAX_PAGE_SIZE);
        List<ModerationActionResponse> lines = jdbc.sql(LINE + """
                WHERE CAST(:member AS bigint) IS NULL OR a.member_id = :member
                ORDER BY a.id DESC OFFSET :offset LIMIT :size
                """).param("member", memberId).param("offset", (long) Math.max(page, 0) * shown).param("size", shown)
                .query(ModerationLogService::read).list();
        long total = jdbc.sql("""
                SELECT count(*) FROM moderation_action WHERE CAST(:member AS bigint) IS NULL OR member_id = :member
                """).param("member", memberId).query(Long.class).single();

        return new ModerationActionPageResponse(lines, total);
    }

    Optional<ModerationActionResponse> line(long id) {
        return jdbc.sql(LINE + "WHERE a.id = :id").param("id", id).query(ModerationLogService::read).optional();
    }

    private static ModerationActionResponse read(ResultSet row, int index) throws SQLException {
        String reason = row.getString("reason_code");
        String message = row.getString("message");
        Instant undoneAt = instant(row, "undone_at");

        return new ModerationActionResponse(row.getLong("id"), ModerationActionKind.valueOf(row.getString("kind")),
                row.getLong("member_id"), row.getString("pseudo"), reason == null ? null : ReportReason.valueOf(reason),
                row.getString("detail"), length(instant(row, "started_at"), instant(row, "ends_at")), row.getString("admin"),
                row.getTimestamp("done_at").toInstant(), undoneAt, row.getBoolean("undoable"),
                message == null ? null : new ActionMailResponse(message, instant(row, "mailed_at"),
                        row.getBoolean("mail_waiting")));
    }

    /** The length whose end falls the closest: the two instants of a suspension may come from two clocks. */
    private static @Nullable SuspensionLengthType length(@Nullable Instant start, @Nullable Instant end) {
        if (start == null) {
            return null;
        }

        if (end == null) {
            return SuspensionLengthType.FINAL;
        }

        return Arrays.stream(SuspensionLengthType.values()).filter(length -> length != SuspensionLengthType.FINAL)
                .min(Comparator.comparing(length -> Duration.between(length.endFrom(start).orElseThrow(), end).abs()))
                .orElseThrow();
    }

    private static @Nullable Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);

        return value == null ? null : value.toInstant();
    }
}
