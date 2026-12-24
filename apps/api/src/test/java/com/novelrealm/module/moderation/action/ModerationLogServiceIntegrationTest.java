package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.action.ModerationActionResponse.ActionMailResponse;

@ModerationGateTest.OnTheDatabase
class ModerationLogServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private ModerationLogService log;

    private Rows rows;
    private long admin;
    private long member;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        admin = new CaseRows(jdbc, reports).administrator();
        member = rows.member("Noctis", 20);
    }

    @Test
    void theLogPagesNewestFirstForEveryoneOrForOneMember() {
        long first = warn(member, null);
        warn(rows.member("Hadriel", 20), null);
        long last = warn(member, null);

        assertThat(log.actions(null, 0, 2).actions()).extracting(ModerationActionResponse::id).startsWith(last).hasSize(2);
        assertThat(log.actions(member, 1, 1).actions()).extracting(ModerationActionResponse::id).containsExactly(first);
        assertThat(log.actions(member, 5, 1).actions()).isEmpty();
        assertThat(log.actions(member, 5, 1).total()).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"1 day, ONE_DAY", "7 days, SEVEN_DAYS", "6 days 23:59:59.9, SEVEN_DAYS", "30 days, THIRTY_DAYS", ", FINAL"})
    void theLengthOfASuspensionIsReadFromItsEnd(String length, SuspensionLengthType expected) {
        long suspension = jdbc.sql("""
                INSERT INTO member_suspension(user_id, reason_code, ends_at)
                VALUES (?, 'SPAM', now() + CAST(? AS interval)) RETURNING id
                """).param(member).param(length).query(Long.class).single();

        assertThat(log.line(warn(member, suspension))).hasValueSatisfying(
                line -> assertThat(line.suspension()).isEqualTo(expected));
    }

    @Test
    void theMailIsReadBackWithTheMomentItLeft() {
        var told = log.write(new DoneActionProjection(ModerationActionKind.WARNED, member, admin, null, null, null, null,
                "Stay kind.", FormerStateProjection.NOTHING));
        assertThat(told.mail()).isEqualTo(new ActionMailResponse("Stay kind.", null, true));

        jdbc.sql("UPDATE moderation_action SET mailed_at = '2026-12-24T10:03:00Z' WHERE id = ?").param(told.id()).update();

        assertThat(log.line(told.id())).hasValueSatisfying(line -> assertThat(line.mail())
                .isEqualTo(new ActionMailResponse("Stay kind.", Instant.parse("2026-12-24T10:03:00Z"), false)));
        assertThat(log.line(warn(member, null))).hasValueSatisfying(line -> assertThat(line.mail()).isNull());
    }

    @Test
    void aMailThatWillNeverLeaveDoesNotWait() {
        long suspension = new CaseRows(jdbc, reports).suspension(member);
        long lifted = told(ModerationActionKind.SUSPENDED, suspension);
        long alsoHidden = told(ModerationActionKind.HID_MESSAGE, suspension);
        long undone = told(ModerationActionKind.WARNED, null);
        long late = told(ModerationActionKind.WARNED, null);
        jdbc.sql("UPDATE member_suspension SET lifted_at = now() WHERE id = ?").param(suspension).update();
        jdbc.sql("UPDATE moderation_action SET undone_at = now() WHERE id = ?").param(undone).update();
        jdbc.sql("UPDATE moderation_action SET done_at = now() - interval '2 days' WHERE id = ?").param(late).update();

        assertThat(log.actions(member, 0, 10).actions()).filteredOn(line -> line.mail() != null && line.mail().waiting())
                .extracting(ModerationActionResponse::id).containsExactly(alsoHidden).doesNotContain(lifted);
    }

    @Test
    void aClosedAccountOfTheTeamLeavesNoNameInTheLog() {
        long action = warn(member, null);
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), email = NULL, provider = NULL, password = NULL, pseudo = 'Deleted account'
                WHERE id = ?
                """).param(admin).update();

        assertThat(log.line(action)).hasValueSatisfying(line -> assertThat(line.admin()).isNull());
    }

    private long told(ModerationActionKind kind, @Nullable Long suspension) {
        return log.write(new DoneActionProjection(kind, member, admin, null, null, null, suspension, "Stay kind.",
                FormerStateProjection.NOTHING)).id();
    }

    private long warn(long about, @Nullable Long suspension) {
        return log.write(new DoneActionProjection(ModerationActionKind.WARNED, about, admin, null, null, null, suspension, null,
                FormerStateProjection.NOTHING)).id();
    }
}
