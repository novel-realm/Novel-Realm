package com.novelrealm.module.account.supervision;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/** Suspends members. A suspended member reads as before and publishes nothing. */
@Service
@Transactional
public class MemberSuspensionService {

    private final JdbcClient jdbc;
    private final SupervisedAccountService accounts;

    MemberSuspensionService(JdbcClient jdbc, SupervisedAccountService accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    /** The suspension in force, the one that ends last when several are. */
    @Transactional(readOnly = true)
    public Optional<SuspensionResponse> current(long memberId) {
        return jdbc.sql("""
                SELECT id, reason_code, started_at, ends_at FROM member_suspension
                WHERE user_id = ? AND lifted_at IS NULL AND (ends_at IS NULL OR ends_at > now())
                ORDER BY ends_at DESC NULLS FIRST, id DESC LIMIT 1
                """).param(memberId).query(MemberSuspensionService::toSuspension).optional();
    }

    /** Suspends a member from now on, in place of the suspension in force. */
    public SuspensionResponse suspend(long memberId, ReportReason reason, SuspensionLengthType length) {
        accounts.requireUnprotected(memberId);
        lift(memberId);

        Instant start = Instant.now();
        OffsetDateTime end = length.endFrom(start).map(MemberSuspensionService::inUtc).orElse(null);

        return jdbc.sql("""
                INSERT INTO member_suspension (user_id, reason_code, started_at, ends_at)
                VALUES (:member, :reason, :start, CAST(:end AS timestamptz)) RETURNING id, reason_code, started_at, ends_at
                """).param("member", memberId).param("reason", reason.name()).param("start", inUtc(start)).param("end", end)
                .query(MemberSuspensionService::toSuspension).single();
    }

    /** Lifts the suspension in force, and gives it back, empty when there was none. */
    public Optional<SuspensionResponse> lift(long memberId) {
        Optional<SuspensionResponse> lifted = current(memberId);

        if (lifted.isPresent()) {
            jdbc.sql("""
                    UPDATE member_suspension SET lifted_at = now()
                    WHERE user_id = ? AND lifted_at IS NULL AND (ends_at IS NULL OR ends_at > now())
                    """).param(memberId).update();
        }

        return lifted;
    }

    /** Puts a lifted suspension back as it was. */
    public void restore(long suspensionId) {
        jdbc.sql("UPDATE member_suspension SET lifted_at = NULL WHERE id = ?").param(suspensionId).update();
    }

    private static SuspensionResponse toSuspension(ResultSet row, int index) throws SQLException {
        @Nullable OffsetDateTime end = row.getObject("ends_at", OffsetDateTime.class);

        return new SuspensionResponse(row.getLong("id"), ReportReason.valueOf(row.getString("reason_code")),
                row.getObject("started_at", OffsetDateTime.class).toInstant(), end == null ? null : end.toInstant());
    }

    private static OffsetDateTime inUtc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
