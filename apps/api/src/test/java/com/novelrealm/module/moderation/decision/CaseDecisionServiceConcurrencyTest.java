package com.novelrealm.module.moderation.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.casefile.ModerationMoveKind;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;

/** Two moderators on one case, each in a transaction of their own. */
@ModerationGateTest.OnTheDatabase
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CaseDecisionServiceConcurrencyTest {

    private static final ModerationDecisionRequest WARNING =
            new ModerationDecisionRequest(ModerationMoveKind.WARN, ReportReason.SPAM, null, null, null);

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private CaseDecisionService service;
    @Autowired private TransactionTemplate transactions;

    @AfterEach
    void remove() {
        jdbc.sql("DELETE FROM users WHERE pseudo IN ('Kaelis', 'Reported', 'Reporter')").update();
    }

    @Test
    void theSecondOfTwoDecisionsAtOnceFindsTheCaseClosed() throws Exception {
        long report = Objects.requireNonNull(transactions.<Long>execute(status -> {
            var rows = new Rows(jdbc);
            var cases = new CaseRows(jdbc, reports);
            cases.administrator();
            long reported = rows.member("Reported", 20);

            return cases.report(rows.member("Reporter", 20), reported, Target.MEMBER, reported, "SPAM");
        }));

        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<?> second = Objects.requireNonNull(transactions.<Future<?>>execute(status -> {
                service.decide(CaseRows.ADMIN, report, WARNING);
                var pending = worker.submit(() -> service.decide(CaseRows.ADMIN, report, WARNING));
                awaitDecision(pending);

                return pending;
            }));

            assertThatThrownBy(() -> second.get(15, TimeUnit.SECONDS)).isInstanceOfSatisfying(ExecutionException.class,
                    failure -> assertThat(failure.getCause()).isInstanceOfSatisfying(ApiException.class,
                            error -> assertThat(error.code()).isEqualTo(ModerationErrorKind.CASE_NOT_OPEN)));
        }

        List<Long> actions = jdbc.sql("SELECT a.id FROM moderation_action a JOIN users u ON u.id = a.member_id WHERE u.pseudo = 'Reported'")
                .query((row, index) -> row.getLong("id")).list();
        assertThat(actions).hasSize(1);
    }

    /** Waits for the decision that this one blocks. */
    private void awaitDecision(Future<?> pending) {
        long start = System.nanoTime();

        while (!pending.isDone() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(10)) {
            if (jdbc.sql("""
                    SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted
                        AND pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                    """).query(Boolean.class).single()) {
                return;
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }

        throw new AssertionError("The second decision did not wait for the first");
    }
}
