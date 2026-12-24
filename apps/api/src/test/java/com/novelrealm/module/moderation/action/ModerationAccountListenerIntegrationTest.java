package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;

@ModerationGateTest.OnTheDatabase
class ModerationAccountListenerIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private ModerationLogService log;
    @Autowired private ApplicationEventPublisher events;

    private CaseRows cases;
    private long admin;
    private long member;

    @BeforeEach
    void prepare() {
        cases = new CaseRows(jdbc, reports);
        admin = cases.administrator();
        member = new Rows(jdbc).member("Noctis", 20);
    }

    @Test
    void theLogForgetsThePseudosTheProfileAndTheWordsOfAMemberWhoClosesTheirAccount() {
        var former = FormerStateProjection.NOTHING.renaming("hunter2", "Noctis")
                .clearing(new ClearedProfileProjection("Write to me", null, null));
        long action = log.write(new DoneActionProjection(ModerationActionKind.RENAMED, member, admin, null, null, "Noctis", null,
                "Dear Noctis", former)).id();

        events.publishEvent(new AccountDeletedEvent(member));

        assertThat(jdbc.sql("SELECT before_state, message, detail FROM moderation_action WHERE id = ?").param(action).query()
                .singleRow()).containsEntry("before_state", null).containsEntry("message", null).containsEntry("detail", null);
    }

    @Test
    void theSuspensionsOfAClosedAccountGoWhileTheLogAndThoseOfOthersStay() {
        long suspension = cases.suspension(member);
        long action = log.write(new DoneActionProjection(ModerationActionKind.SUSPENDED, member, admin, null, null, null, suspension,
                null, FormerStateProjection.NOTHING)).id();
        long other = cases.suspension(new Rows(jdbc).member("Moonquill", 20));

        events.publishEvent(new AccountDeletedEvent(member));

        assertThat(jdbc.sql("SELECT id FROM member_suspension").query((row, index) -> row.getLong("id")).list())
                .contains(other).doesNotContain(suspension);
        assertThat(log.line(action)).hasValueSatisfying(line -> {
            assertThat(line.kind()).isEqualTo(ModerationActionKind.SUSPENDED);
            assertThat(line.suspension()).isNull();
        });
    }
}
