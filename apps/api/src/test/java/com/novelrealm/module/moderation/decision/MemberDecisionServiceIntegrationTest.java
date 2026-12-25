package com.novelrealm.module.moderation.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.action.ModerationActionKind;
import com.novelrealm.platform.web.ApiException;

@ModerationGateTest.OnTheDatabase
class MemberDecisionServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private MemberDecisionService service;
    @Autowired private MemberSupervisionService members;
    @Autowired private MemberSuspensionService suspensions;

    private CaseRows cases;
    private long member;

    @BeforeEach
    void prepare() {
        cases = new CaseRows(jdbc, reports);
        cases.administrator();
        member = new Rows(jdbc).member("hunter2", 20);
    }

    @Test
    void aRenameShowsTheNewPseudoAloneAndKeepsTheFormerForTheUndo() {
        when(members.rename(member, "Brume")).thenAnswer(call -> {
            jdbc.sql("UPDATE users SET pseudo = 'Brume' WHERE id = ?").param(member).update();

            return "hunter2";
        });

        var action = service.rename(CaseRows.ADMIN, member, "Brume");

        assertThat(action.kind()).isEqualTo(ModerationActionKind.RENAMED);
        assertThat(action.pseudo()).isEqualTo("Brume");
        assertThat(action.detail()).isEqualTo("Brume");
        assertThat(action.admin()).isEqualTo("Kaelis");
        assertThat(action.toString()).doesNotContain("hunter2");
        assertThat(jdbc.sql("SELECT before_state #>> '{renaming,former}' FROM moderation_action WHERE id = ?").param(action.id())
                .query(String.class).single()).isEqualTo("hunter2");
    }

    @Test
    void theLogNeverHoldsATemporaryPassword() {
        when(members.resetPassword(member)).thenReturn("s3cret-once");

        assertThat(service.resetPassword(CaseRows.ADMIN, member).password()).isEqualTo("s3cret-once");

        assertThat(jdbc.sql("SELECT kind || '|' || to_jsonb(a) FROM moderation_action a WHERE member_id = ?").param(member)
                .query(String.class).single()).startsWith("RESET_PASSWORD").doesNotContain("s3cret-once");
    }

    @Test
    void aSuspensionIsLoggedWithItsLengthAndWhatTheMemberIsTold() {
        long suspension = cases.suspension(member);
        when(suspensions.current(member)).thenReturn(Optional.empty());
        when(suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.SEVEN_DAYS))
                .thenReturn(new SuspensionResponse(suspension, ReportReason.SPAM, Instant.now(), null));

        var action = service.suspend(CaseRows.ADMIN, member,
                new SuspendMemberRequest(SuspensionLengthType.SEVEN_DAYS, ReportReason.SPAM, "Too many links."));

        assertThat(action.suspension()).isEqualTo(SuspensionLengthType.SEVEN_DAYS);
        assertThat(jdbc.sql("SELECT message FROM moderation_action WHERE id = ?").param(action.id()).query(String.class).single())
                .isEqualTo("Too many links.");
    }

    @Test
    void nothingIsLiftedFromAMemberWhoIsNotSuspended() {
        when(suspensions.lift(member)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.lift(CaseRows.ADMIN, member)).isInstanceOf(ApiException.class);

        assertThat(jdbc.sql("SELECT count(*) FROM moderation_action WHERE member_id = ?").param(member).query(Long.class).single())
                .isZero();
    }

    @Test
    void countingAMemberWithTheTeamIsNoActionOfTheLog() {
        service.setTeam(member, true);

        verify(members).setTeam(member, true);
        assertThat(jdbc.sql("SELECT count(*) FROM moderation_action WHERE member_id = ?").param(member).query(Long.class).single())
                .isZero();
    }
}
