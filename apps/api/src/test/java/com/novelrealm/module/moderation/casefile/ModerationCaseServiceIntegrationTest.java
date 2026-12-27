package com.novelrealm.module.moderation.casefile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.casefile.ModerationCaseDetailResponse.CaseReportResponse;
import com.novelrealm.module.moderation.casefile.ModerationCaseDetailResponse.ThreadLineResponse;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;

@ModerationGateTest.OnTheDatabase
class ModerationCaseServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private ModerationCaseService service;
    @Autowired private MemberSupervisionService members;

    private Rows rows;
    private CaseRows cases;
    private long novel;
    private long author;
    private long reader;
    private long other;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        cases = new CaseRows(jdbc, reports);
        novel = rows.novel("Lantern City", "chikari", 5);
        author = rows.member("Noctis", 20);
        reader = rows.member("Moonquill", 20);
        other = rows.member("Hadriel", 20);
    }

    @Test
    void theCasesComeOldestFirstOnePerTargetAndPageByPage() {
        long first = comment("First");
        long second = comment("Second");
        long third = comment("Third");
        cases.report(reader, author, Target.CHAPTER_COMMENT, first, "SPAM");
        long secondReport = cases.report(reader, author, Target.CHAPTER_COMMENT, second, "SPAM");
        long thirdReport = cases.report(reader, author, Target.CHAPTER_COMMENT, third, "SPAM");
        long firstAgain = cases.report(other, author, Target.CHAPTER_COMMENT, first, "SPAM");

        var page = service.openCases(null, 2);
        var next = service.openCases(page.nextCursor(), 2);

        assertThat(page.items()).extracting(ModerationCaseResponse::id).containsExactly(firstAgain, secondReport);
        assertThat(page.items()).extracting(ModerationCaseResponse::reports).containsExactly(2L, 1L);
        assertThat(next.items()).extracting(ModerationCaseResponse::id).containsExactly(thirdReport);
        assertThat(next.nextCursor()).isNull();
    }

    @Test
    void aReviewedOrExpiredReportWaitsForNobody() {
        long reviewed = cases.report(reader, author, Target.CHAPTER_COMMENT, comment("First"), "SPAM");
        long expired = cases.report(reader, author, Target.CHAPTER_COMMENT, comment("Second"), "SPAM");
        jdbc.sql("UPDATE social_report SET reviewed_at = now() WHERE id = ?").param(reviewed).update();
        jdbc.sql("UPDATE social_report SET expired_at = now() WHERE id = ?").param(expired).update();

        assertThat(service.openCases(null, 10).items()).isEmpty();
        assertThatThrownBy(() -> service.openCase(reviewed)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo(ModerationErrorKind.CASE_NOT_OPEN));
        assertThatThrownBy(() -> service.openCase(expired)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.openCase(0)).isInstanceOf(ApiException.class);
    }

    @Test
    void theReasonGivenMostNamesTheCaseThenTheNewestOne() {
        long comment = comment("Buy now");
        long third = rows.member("Arcadia", 20);
        cases.report(reader, author, Target.CHAPTER_COMMENT, comment, null);
        assertThat(only().reason()).isEqualTo(ReportReason.OTHER);

        cases.report(other, author, Target.CHAPTER_COMMENT, comment, "SPAM");
        cases.report(third, author, Target.CHAPTER_COMMENT, comment, "HARASSMENT");
        assertThat(only().reason()).isEqualTo(ReportReason.HARASSMENT);

        cases.report(rows.member("Wisteria", 20), author, Target.CHAPTER_COMMENT, comment, "SPAM");
        assertThat(only().reason()).isEqualTo(ReportReason.SPAM);
    }

    @Test
    void theExcerptIsWhatTheNewestReportSawWhateverItBecame() {
        long comment = comment("Before");
        cases.report(reader, author, Target.CHAPTER_COMMENT, comment, "SPAM");
        jdbc.sql("UPDATE chapter_comment SET body = 'After' WHERE id = ?").param(comment).update();
        cases.report(other, author, Target.CHAPTER_COMMENT, comment, "SPAM");
        jdbc.sql("UPDATE chapter_comment SET body = '', deleted_at = now() WHERE id = ?").param(comment).update();

        assertThat(only().excerpt()).isEqualTo("After");
        assertThat(detail().thread()).containsExactly(new ThreadLineResponse(author, "Noctis", "After", true));
    }

    @Test
    void aLongThreadKeepsItsRootAndTheAnswersClosestToTheReportedOne() {
        long root = rows.comments(reader, rows.chapter(novel, 2), "Root", 0);
        List<Long> answers = IntStream.rangeClosed(1, 20)
                .mapToObj(number -> cases.answers(author, root, "Answer " + number)).toList();
        jdbc.sql("UPDATE chapter_comment SET deleted_at = now() WHERE id = ?").param(answers.get(13)).update();
        jdbc.sql("UPDATE chapter_comment SET deleted_at = now(), hidden_at = now() WHERE id = ?").param(answers.get(12)).update();
        cases.report(other, author, Target.CHAPTER_COMMENT, answers.get(14), "SPAM");

        var thread = detail().thread();

        assertThat(thread).extracting(ThreadLineResponse::body).containsExactly("Root", "Answer 12", "Answer 13", null,
                "Answer 15", "Answer 16", "Answer 17", "Answer 18");
        assertThat(thread).filteredOn(ThreadLineResponse::reported).extracting(ThreadLineResponse::body).containsExactly("Answer 15");
    }

    @Test
    void aReplyIsReadUnderItsPostEvenOnceItsAuthorRemovedIt() {
        long post = cases.posts(reader, novel, "A slow arc, no?");
        cases.replies(other, post, "I like it");
        long reply = cases.replies(author, post, "Nobody reads you");
        cases.report(reader, author, Target.REPLY, reply, post, "HARASSMENT");
        jdbc.sql("DELETE FROM social_reply WHERE id = ?").param(reply).update();

        var detail = detail();

        assertThat(detail.novelTitle()).isEqualTo("Lantern City");
        assertThat(detail.thread()).extracting(ThreadLineResponse::body)
                .containsExactly("A slow arc, no?", "I like it", "Nobody reads you");
        assertThat(detail.thread().getLast().reported()).isTrue();
    }

    @Test
    void onlyTheReportedMessageLeavesAPrivateConversation() {
        long conversation = cases.conversation(author, reader);
        cases.writes(reader, conversation, "Do I know you?");
        long message = cases.writes(author, conversation, "Answer me or I go on");
        cases.writes(reader, conversation, "Leave me alone");
        cases.report(reader, author, Target.MESSAGE, message, conversation, "HARASSMENT");

        var detail = detail();

        assertThat(detail.thread()).containsExactly(new ThreadLineResponse(author, "Noctis", "Answer me or I go on", true));
        assertThat(detail.toString()).doesNotContain("Do I know you?", "Leave me alone");
    }

    @Test
    void aReportedConversationSaysNothingOfItsMessages() {
        long conversation = cases.conversation(author, reader);
        cases.writes(author, conversation, "Answer me or I go on");
        cases.report(reader, author, Target.CONVERSATION, conversation, "HARASSMENT");

        var detail = detail();

        assertThat(detail.summary().excerpt()).isNull();
        assertThat(detail.thread()).isEmpty();
        assertThat(detail.toString()).doesNotContain("Answer me");
    }

    @Test
    void eachReportTellsHowFarItsReaderIsInTheNovel() {
        long comment = comment("She dies");
        long reading = rows.opens(reader, novel);
        rows.finishes(reading, 1, 3);
        rows.finishes(reading, 4, 2);
        jdbc.sql("""
                INSERT INTO member_chapter(member_novel_id, user_id, address, name, number, chapter_id, seq)
                SELECT ?, ?, address, title, 5, id, 1 FROM chapters WHERE novel_id = ? AND chapter_number = 5
                """).params(reading, reader, novel).update();
        cases.report(reader, author, Target.CHAPTER_COMMENT, comment, "SPOILER");
        cases.report(other, author, Target.CHAPTER_COMMENT, comment, "SPOILER");

        var detail = detail();

        assertThat(detail.reports()).extracting(CaseReportResponse::readUpTo).containsExactly(4L, null);
        assertThat(detail.novelId()).isEqualTo(novel);
        assertThat(detail.chapter()).isEqualTo(2);
        assertThat(detail.chapters()).isEqualTo(5);
        assertThat(detail.moves()).containsExactly(ModerationMoveKind.MARK_SPOILER, ModerationMoveKind.HIDE,
                ModerationMoveKind.WARN, ModerationMoveKind.DISMISS);
    }

    @Test
    void aReportAboutAnAdministratorIsOnlySettled() {
        cases.report(reader, author, Target.CHAPTER_COMMENT, comment("She dies"), "SPOILER");
        when(members.isAdministrator(author)).thenReturn(true);

        assertThat(detail().moves()).containsExactly(ModerationMoveKind.DISMISS);
    }

    @Test
    void theMemberComesWithTheirMessagesAndTheSanctionsThatStillStand() {
        long comment = comment("She dies");
        cases.report(reader, author, Target.CHAPTER_COMMENT, comment, "SPOILER");
        jdbc.sql("""
                INSERT INTO moderation_action(kind, member_id, undone_at)
                VALUES ('WARNED', :member, NULL), ('HID_MESSAGE', :member, now()), ('DISMISSED', :member, NULL)
                """).param("member", author).update();

        var member = detail().member();

        assertThat(member.messages()).isEqualTo(1);
        assertThat(member.sanctions()).isEqualTo(1);
        assertThat(member.suspension()).isNull();
    }

    private long comment(String body) {
        return rows.comments(author, rows.chapter(novel, 2), body, 0);
    }

    private ModerationCaseResponse only() {
        var items = service.openCases(null, 10).items();
        assertThat(items).hasSize(1);

        return items.getFirst();
    }

    private ModerationCaseDetailResponse detail() {
        return service.openCase(only().id());
    }
}
