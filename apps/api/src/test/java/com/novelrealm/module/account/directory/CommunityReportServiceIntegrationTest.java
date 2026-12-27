package com.novelrealm.module.account.directory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.platform.web.ApiException;

@SpringBootTest
@RecordApplicationEvents
@Import(PostgresContainerConfiguration.class)
class CommunityReportServiceIntegrationTest {

    private static final Path MIGRATIONS = Path.of("../../db/migrations");

    @Autowired private JdbcClient jdbc;
    @Autowired private JdbcTemplate scripts;
    @Autowired private TransactionTemplate transactions;
    @Autowired private CommunityReportService reports;
    private long reader;
    private long member;

    @BeforeEach
    void prepare() {
        reader = user("ReportReader");
        member = user("ReportMember");
    }

    @AfterEach
    void remove() {
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", List.of(reader, member)).update();
    }

    @ParameterizedTest
    @EnumSource(value = Target.class, names = {"MEMBER", "CONVERSATION"})
    void anOpenReportConfirmsItsRetryAndRefusesAnotherReasonUntilItIsReviewed(Target kind) {
        submit(kind, "SPAM", "First");
        submit(kind, "SPAM", "First");

        assertRefused(kind, "HARASSMENT", "First");
        assertRefused(kind, "SPAM", "Second");
        assertStored("First");

        review();
        submit(kind, "HARASSMENT", "Second");

        assertStored("First", "Second");
        assertThat(jdbc.sql("SELECT count(*) FROM social_report WHERE reporter_id = ? AND evidence IS NOT NULL")
                .param(reader).query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void onlyStoredReportsCountTowardsTheLimit() {
        submit(Target.MEMBER, "SPAM", "First");
        submit(Target.MEMBER, "SPAM", "First");
        assertRefused(Target.MEMBER, "SPAM", "Second");

        assertThat(jdbc.sql("SELECT used FROM community_usage WHERE user_id = ? AND action = 'REPORT'")
                .param(reader).query(Integer.class).single()).isOne();
    }

    @Test
    void onlyAReportThatJoinsTheQueueIsAnnounced(ApplicationEvents events) {
        submit(Target.MEMBER, "SPAM", "First");
        submit(Target.MEMBER, "SPAM", "First");

        assertThat(events.stream(ReportSubmittedEvent.class).map(ReportSubmittedEvent::reportId))
                .isEqualTo(waiting());
    }

    @Test
    void aReportSentDuringTheReviewOfThePreviousOneIsStored() throws Exception {
        submit(Target.MEMBER, "SPAM", "First");

        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<?> second = Objects.requireNonNull(transactions.<Future<?>>execute(status -> {
                review();
                var pending = worker.submit(() -> submit(Target.MEMBER, "SPAM", "First"));
                awaitSubmission(pending);

                return pending;
            }));

            second.get(15, TimeUnit.SECONDS);
        }

        assertThat(jdbc.sql("SELECT reviewed_at IS NULL FROM social_report WHERE reporter_id = ? ORDER BY id")
                .param(reader).query(Boolean.class).list()).containsExactly(false, true);
    }

    @Test
    void aSettledReportWaitsAgainUnlessItsReaderSentAnotherOrItsEvidenceIsGone() {
        submit(Target.MEMBER, "SPAM", "First");
        List<Long> first = settle();
        submit(Target.MEMBER, "HARASSMENT", "Second");

        reopen(first);
        assertThat(waiting()).hasSize(1).doesNotContainAnyElementsOf(first);

        List<Long> second = settle();
        reopen(second);
        assertThat(waiting()).isEqualTo(second);

        assertThat(settle()).isEqualTo(second);
        assertThat(settle()).isEmpty();
        jdbc.sql("UPDATE social_report SET expired_at = now() WHERE id IN (:ids)").param("ids", second).update();
        reopen(second);
        assertThat(waiting()).isEmpty();
    }

    /** Every deployment plays all the migrations again, on a database where readers have reported a target twice. */
    @Test
    void theMigrationsReplayOverRepeatedReports() throws Exception {
        submit(Target.MEMBER, "SPAM", "First");
        review();
        submit(Target.MEMBER, "SPAM", "Second");

        for (int i = 0; i < 2; i++) {
            scripts.execute(Files.readString(MIGRATIONS.resolve("2026-12-21_34_community.sql")));
            scripts.execute(Files.readString(MIGRATIONS.resolve("2026-12-21_35_repeat_reports.sql")));
        }

        assertStored("First", "Second");
        assertRefused(Target.MEMBER, "SPAM", "Third");
        review();
        submit(Target.MEMBER, "SPAM", "Third");
        assertStored("First", "Second", "Third");
    }

    /** Wait for the submission blocked by this review, independent of other tests in the same database. */
    private void awaitSubmission(Future<?> pending) {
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

        throw new AssertionError("The submission did not wait for the review");
    }

    private List<Long> settle() {
        return Objects.requireNonNull(transactions.execute(status -> reports.settle(Target.MEMBER, member)));
    }

    private void reopen(List<Long> settled) {
        transactions.executeWithoutResult(status -> reports.reopen(settled));
    }

    private List<Long> waiting() {
        return jdbc.sql("SELECT id FROM social_report WHERE reporter_id = ? AND reviewed_at IS NULL").param(reader)
                .query((row, index) -> row.getLong("id")).list();
    }

    private void submit(Target kind, String reason, String detail) {
        long target = kind == Target.MEMBER ? member : 1;
        transactions.executeWithoutResult(status -> reports.submit(reader, member, kind, target, null, reason, detail));
    }

    private void assertRefused(Target kind, String reason, String detail) {
        assertThatThrownBy(() -> submit(kind, reason, detail)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo(AccountErrorKind.ALREADY_REPORTED));
    }

    private void review() {
        jdbc.sql("UPDATE social_report SET reviewed_at = now() WHERE reporter_id = ? AND reviewed_at IS NULL")
                .param(reader).update();
    }

    private void assertStored(String... reasons) {
        assertThat(jdbc.sql("SELECT reason FROM social_report WHERE reporter_id = ? ORDER BY id").param(reader)
                .query(String.class).list()).containsExactly(reasons);
    }

    private long user(String name) {
        return jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(name, name + "@example.test").query(Long.class).single();
    }
}
