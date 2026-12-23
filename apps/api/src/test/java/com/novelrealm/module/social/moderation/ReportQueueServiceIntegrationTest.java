package com.novelrealm.module.social.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
class ReportQueueServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private ReportQueueService queue;
    @Autowired private CommunityReportService reports;

    @Test
    void onlyExpiredEvidenceIsRemovedAndTheCaseRemainsVisible() {
        long member = member("Reported");
        long pending = report(member, "First", 181, null);
        long resolved = report(member, "Second", 200, 91);
        long overdue = report(member, "Late", 182, 1);
        long recent = report(member, "Third", 179, null);
        long closed = report(member, "Fourth", 202, 89);
        jdbc.sql("INSERT INTO report_image VALUES ('old', 'bytes'), ('shared', 'bytes')").update();
        jdbc.sql("INSERT INTO report_attachment VALUES (?, 'old', 0), (?, 'shared', 0), (?, 'shared', 0)")
                .params(pending, resolved, recent).update();

        queue.expire();
        queue.expire();

        assertThat(jdbc.sql("SELECT id FROM social_report WHERE member_id = ? AND expired_at IS NOT NULL AND evidence IS NULL AND reason IS NULL")
                .param(member).query(Long.class).list()).containsExactlyInAnyOrder(pending, resolved, overdue);
        assertThat(jdbc.sql("SELECT id FROM social_report WHERE member_id = ? AND evidence IS NOT NULL")
                .param(member).query(Long.class).list()).containsExactlyInAnyOrder(recent, closed);
        assertThat(jdbc.sql("SELECT source FROM report_image WHERE source IN ('shared','old')").query(String.class).list())
                .containsExactly("shared");
        assertThat(queue.submissions(pending, null, 10).items().getFirst().expired()).isTrue();
    }

    @Test
    void aReaderReportsAMemberAgainAfterTheReviewWithNewEvidence() {
        long member = member("Reported");
        long reader = member("Reader");
        long first = submit(reader, member, "Before");
        queue.review(first);

        long second = submit(reader, member, "After");

        assertThat(queue.submissions(first, null, 10).items()).singleElement().satisfies(submission -> {
            assertThat(submission.reviewed()).isTrue();
            assertThat(submission.snapshot()).contains("Before");
        });
        assertThat(queue.submissions(second, null, 10).items()).singleElement().satisfies(submission -> {
            assertThat(submission.reviewed()).isFalse();
            assertThat(submission.snapshot()).contains("After");
        });

        queue.review(second);
        assertThat(queue.submissions(second, null, 10).items()).extracting(ReportQueueService.SubmissionResponse::id)
                .containsExactly(second, first);
    }

    @Test
    void anExpiredReportStaysInItsCaseWithoutBlockingANewOne() {
        long member = member("Reported");
        long reader = member("Reader");
        long first = submit(reader, member, "Before");
        jdbc.sql("UPDATE social_report SET created_at = now() - interval '181 days' WHERE id = ?").param(first).update();
        queue.expire();

        long second = submit(reader, member, "After");

        var submissions = queue.submissions(second, null, 10).items();
        assertThat(submissions).extracting(ReportQueueService.SubmissionResponse::id).containsExactly(second, first);
        assertThat(submissions.getFirst().snapshot()).contains("After");
        assertThat(submissions.getLast().expired()).isTrue();
        assertThat(submissions.getLast().snapshot()).isNull();
    }

    @ParameterizedTest
    @EnumSource(Target.class)
    void theQueueListsEveryKindOfReport(Target kind) {
        long member = member("Reported");
        long report = jdbc.sql("""
                INSERT INTO social_report(reporter_id, member_id, target_id, kind, reason_code)
                VALUES (?, ?, ?, ?, 'SPAM') RETURNING id
                """).params(member("Reader"), member, member, kind.name()).query(Long.class).single();

        assertThat(queue.cases(kind.name(), null, false, null, 1).items()).singleElement().satisfies(reported -> {
            assertThat(reported.id()).isEqualTo(report);
            assertThat(reported.targetId()).isEqualTo(member);
            assertThat(reported.counts()).isEqualTo("{\"SPAM\": 1}");
        });

        queue.review(report);

        assertThat(queue.cases(kind.name(), null, false, null, 1).items()).isEmpty();
        assertThat(queue.cases(kind.name(), null, true, null, 1).items())
                .extracting(ReportQueueService.CaseResponse::id).containsExactly(report);
    }

    /** The same reason and words each time: only the state of the previous report makes this one a new one. */
    private long submit(long reader, long member, String bio) {
        jdbc.sql("UPDATE users SET bio = ? WHERE id = ?").params(bio, member).update();
        reports.submit(reader, member, Target.MEMBER, member, null, "HARASSMENT", "Insults");

        return jdbc.sql("SELECT max(id) FROM social_report WHERE reporter_id = ?").param(reader).query(Long.class).single();
    }

    private long member(String name) {
        return jdbc.sql("INSERT INTO users(pseudo, email, created_at, updated_at) VALUES (?, ?, now(), now()) RETURNING id")
                .params(name, name + "@example.test").query(Long.class).single();
    }

    private long report(long member, String reporter, int age, @org.jspecify.annotations.Nullable Integer reviewed) {
        return jdbc.sql("""
                INSERT INTO social_report(reporter_id, member_id, target_id, kind, reason, evidence, created_at, reviewed_at)
                VALUES (?, ?, ?, 'MEMBER', 'private', '{}', now() - make_interval(days => ?),
                    now() - make_interval(days => ?)) RETURNING id
                """).param(member(reporter)).param(member).param(member).param(age).param(reviewed).query(Long.class).single();
    }
}
