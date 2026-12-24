package com.novelrealm.module.account.supervision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.user.UserNotFoundException;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class MemberSuspensionServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private MemberSuspensionService suspensions;

    private long member;

    @BeforeEach
    void prepare() {
        member = new Rows(jdbc).member("Member", 30);
    }

    @Test
    void aSuspensionRunsForItsLengthAndAFinalOneHasNoEnd() {
        var week = suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.SEVEN_DAYS);

        assertThat(week.endsAt()).isEqualTo(week.startedAt().plus(Duration.ofDays(7)));
        assertThat(suspensions.current(member)).contains(week);
        assertThat(suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.FINAL).endsAt()).isNull();
    }

    @Test
    void suspendingAgainReplacesTheSuspensionInForceEvenByAShorterOne() {
        suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.FINAL);

        var day = suspensions.suspend(member, ReportReason.HARASSMENT, SuspensionLengthType.ONE_DAY);

        assertThat(suspensions.current(member)).contains(day);
    }

    @Test
    void aLiftedSuspensionComesBackAsItWas() {
        var week = suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.SEVEN_DAYS);

        assertThat(suspensions.lift(member)).contains(week);
        assertThat(suspensions.current(member)).isEmpty();
        assertThat(suspensions.lift(member)).isEmpty();

        suspensions.restore(week.id());

        assertThat(suspensions.current(member)).contains(week);
    }

    @Test
    void aSuspensionPastItsEndIsNoLongerInForce() {
        jdbc.sql("""
                INSERT INTO member_suspension(user_id, reason_code, started_at, ends_at)
                VALUES (?, 'SPAM', now() - interval '2 days', now() - interval '1 day')
                """).param(member).update();

        assertThat(suspensions.current(member)).isEmpty();
        assertThat(suspensions.lift(member)).isEmpty();
    }

    @Test
    void onlyAPresentMemberCanBeSuspended() {
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), pseudo = 'Deleted account', email = NULL, password = NULL, provider = NULL
                WHERE id = ?
                """).param(member).update();

        assertThatThrownBy(() -> suspensions.suspend(member, ReportReason.SPAM, SuspensionLengthType.ONE_DAY))
                .isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> suspensions.suspend(0, ReportReason.SPAM, SuspensionLengthType.ONE_DAY))
                .isInstanceOf(UserNotFoundException.class);
    }
}
