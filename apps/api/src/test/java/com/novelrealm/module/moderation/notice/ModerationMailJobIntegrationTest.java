package com.novelrealm.module.moderation.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.platform.mail.MailService;

@SpringBootTest
@Import(PostgresContainerConfiguration.class)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ModerationMailJobIntegrationTest {

    private final MailService mailService = mock(MailService.class);

    @Autowired private JdbcClient jdbc;
    @Autowired private ModerationNoticeRepository notices;

    private ModerationMailJob job;

    @BeforeEach
    void prepare() {
        job = new ModerationMailJob(notices, new ModerationMailService(mailService), "team@example.test");
    }

    @Test
    void aMessageLeavesOnceTwoMinutesAfterTheAction() {
        action("Told", "fr", "Stay kind.", "3 minutes");
        action("Early", "fr", "Stay kind.", "1 minute");
        action("Stale", "fr", "Stay kind.", "2 days");
        long undone = action("Undone", "fr", "Stay kind.", "3 minutes");
        jdbc.sql("UPDATE moderation_action SET undone_at = now() WHERE id = ?").param(undone).update();

        job.sendDue();
        job.sendDue();

        verify(mailService).sendHtml(eq("told@example.test"), eq("A message from the Novel Realm team"), contains("Hello Told,"));
        verifyNoMoreInteractions(mailService);
    }

    @Test
    void aSuspensionLiftedBeforeItsMailLeftIsNotToldOf() {
        long suspended = action("Lifted", "en", "Your account is suspended.", "3 minutes");
        jdbc.sql("""
                WITH lifted AS (
                    INSERT INTO member_suspension(user_id, reason_code, lifted_at)
                    SELECT member_id, 'SPAM', now() FROM moderation_action WHERE id = :action RETURNING id)
                UPDATE moderation_action SET kind = 'SUSPENDED', suspension_id = (SELECT id FROM lifted) WHERE id = :action
                """).param("action", suspended).update();

        job.sendDue();

        verifyNoInteractions(mailService);
    }

    @Test
    void theMailCarriesNoMarkupOfTheMemberNorOfTheModerator() {
        action("<b>Eve</b>", "en", "Read <a href=//ev.il>this</a>\nthen that", "3 minutes");

        job.sendDue();

        verify(mailService).sendHtml(any(), eq("A message from the Novel Realm team"),
                contains("<p>Hello &lt;b&gt;Eve&lt;/b&gt;,</p>\n  <p>Read &lt;a href=//ev.il&gt;this&lt;/a&gt;<br>then that</p>"));
    }

    @Test
    void aMailThatFailsLeavesTheOthersAndGoesOutLaterWithoutAWordInTheLog(CapturedOutput output) {
        action("Refused", "en", "Stay kind.", "4 minutes");
        action("Told", "en", "Stay kind.", "3 minutes");
        doThrow(new MailSendException("refused@example.test: Stay kind.")).doNothing()
                .when(mailService).sendHtml(eq("refused@example.test"), any(), any());

        job.sendDue();
        job.sendDue();

        verify(mailService, times(2)).sendHtml(eq("refused@example.test"), any(), any());
        verify(mailService, times(1)).sendHtml(eq("told@example.test"), any(), any());
        assertThat(output).contains("did not leave: MailSendException").doesNotContain("Stay kind.", "refused@example.test");
    }

    @Test
    void aServerWithoutAMailAccountLeavesTheMessagesAlone() {
        long action = action("Told", "en", "Stay kind.", "3 minutes");

        new ModerationMailJob(notices, new ModerationMailService(mailService), "").sendDue();

        verifyNoInteractions(mailService);
        assertThat(jdbc.sql("SELECT mailed_at IS NULL FROM moderation_action WHERE id = ?").param(action).query(Boolean.class)
                .single()).isTrue();
    }

    private long action(String pseudo, String language, String message, String ago) {
        long member = new Rows(jdbc).member(pseudo, 20);
        jdbc.sql("UPDATE users SET language = ?, email = ? WHERE id = ?")
                .params(language, pseudo.replaceAll("\\W", "").toLowerCase(Locale.ROOT) + "@example.test", member).update();

        return jdbc.sql("""
                INSERT INTO moderation_action(kind, member_id, message, done_at)
                VALUES ('WARNED', ?, ?, now() - CAST(? AS interval)) RETURNING id
                """).params(member, message, ago).query(Long.class).single();
    }
}
