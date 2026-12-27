package com.novelrealm.module.moderation.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.failure.AccountErrorKind;
import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionLengthType;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.discussion.takedown.ChapterCommentTakedownService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.action.ModerationActionKind;
import com.novelrealm.module.moderation.casefile.ModerationMoveKind;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.module.passage.takedown.PassageCommentTakedownService;
import com.novelrealm.module.social.takedown.PostAnchorProjection;
import com.novelrealm.module.social.takedown.PostTakedownService;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;
import com.novelrealm.platform.web.ErrorKind.Platform;

@ModerationGateTest.OnTheDatabase
class CaseDecisionServiceIntegrationTest {

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private CaseDecisionService service;
    @Autowired private ChapterCommentTakedownService chapterComments;
    @Autowired private PassageCommentTakedownService passageComments;
    @Autowired private PostTakedownService posts;
    @Autowired private MemberSupervisionService members;
    @Autowired private MemberSuspensionService suspensions;

    private Rows rows;
    private CaseRows cases;
    private long novel;
    private long author;
    private long reader;
    private long comment;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        cases = new CaseRows(jdbc, reports);
        cases.administrator();
        novel = rows.novel("Lantern City", "chikari", 5);
        author = rows.member("Noctis", 20);
        reader = rows.member("Moonquill", 20);
        comment = rows.comments(author, rows.chapter(novel, 2), "She dies", 0);
    }

    @Test
    void hidingAMessageSettlesEveryReportAboutItAndNoOther() {
        long first = report(reader, Target.CHAPTER_COMMENT, comment);
        long second = report(rows.member("Hadriel", 20), Target.CHAPTER_COMMENT, comment);
        long elsewhere = report(reader, Target.MEMBER, author);
        when(chapterComments.hide(comment)).thenReturn(true);

        var action = service.decide(CaseRows.ADMIN, first, request(ModerationMoveKind.HIDE, null, null, " Stay kind. "));

        assertThat(action.kind()).isEqualTo(ModerationActionKind.HID_MESSAGE);
        assertThat(action.reason()).isEqualTo(ReportReason.SPAM);
        assertThat(waiting()).containsExactly(elsewhere);
        assertThat(jdbc.sql("""
                SELECT message, target_kind, target_id, before_state ->> 'hid' AS hid, before_state ->> 'reports' AS reports
                FROM moderation_action WHERE id = ?
                """).param(action.id()).query().singleRow()).containsEntry("message", "Stay kind.")
                .containsEntry("target_kind", "CHAPTER_COMMENT").containsEntry("target_id", comment)
                .containsEntry("hid", "true").containsEntry("reports", "[" + first + ", " + second + "]");
    }

    @Test
    void aMessageItsAuthorWithdrewMeanwhileStillClosesTheCase() {
        long report = report(reader, Target.CHAPTER_COMMENT, comment);
        jdbc.sql("UPDATE chapter_comment SET body = '', deleted_at = now() WHERE id = ?").param(comment).update();

        var action = service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.HIDE, null, null, null));

        assertThat(waiting()).isEmpty();
        assertThat(jdbc.sql("SELECT before_state ->> 'hid' FROM moderation_action WHERE id = ?").param(action.id())
                .query(String.class).single()).isEqualTo("false");
    }

    @Test
    void aPostWaitsForTheChapterAndTheLogKeepsItsFormerAnchor() {
        long post = cases.posts(author, novel, "What an ending");
        long report = report(reader, Target.POST, post);
        when(posts.anchor(post, 4)).thenReturn(new PostAnchorProjection(novel, null));

        var action = service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.HIDE_UNTIL_CHAPTER, 4L, null, null));

        assertThat(action.detail()).isEqualTo("4");
        assertThat(jdbc.sql("SELECT before_state -> 'anchor' ->> 'novelId' FROM moderation_action WHERE id = ?")
                .param(action.id()).query(Long.class).single()).isEqualTo(novel);
        assertRefused(Platform.FIELD_REQUIRED, () -> service.decide(CaseRows.ADMIN,
                report(reader, Target.POST, cases.posts(author, novel, "Again")),
                request(ModerationMoveKind.HIDE_UNTIL_CHAPTER, null, null, null)));
    }

    @Test
    void aPostWithdrawnMeanwhileIsNotAnchored() {
        long post = cases.posts(author, novel, "What an ending");
        long report = report(reader, Target.POST, post);
        jdbc.sql("SELECT social_withdraw_post(?, false)").param(post).query().listOfRows();

        service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.HIDE_UNTIL_CHAPTER, 4L, null, null));

        verify(posts, never()).anchor(anyLong(), anyLong());
        assertThat(waiting()).isEmpty();
    }

    @Test
    void aSuspensionComesWithTheDecisionAndRemembersTheOneItReplaces() {
        long former = cases.suspension(author);
        long next = cases.suspension(author);
        long report = report(reader, Target.MEMBER, author);
        when(suspensions.current(author)).thenReturn(Optional.of(suspension(former)));
        when(suspensions.suspend(author, ReportReason.SPAM, SuspensionLengthType.SEVEN_DAYS)).thenReturn(suspension(next));
        when(members.clearProfile(author)).thenReturn(new ClearedProfileProjection("Write to me", "/uploads/a.jpg", null));

        var action = service.decide(CaseRows.ADMIN, report,
                request(ModerationMoveKind.CLEAR_PROFILE, null, SuspensionLengthType.SEVEN_DAYS, null));

        assertThat(action.kind()).isEqualTo(ModerationActionKind.CLEARED_PROFILE);
        assertThat(action.suspension()).isEqualTo(SuspensionLengthType.SEVEN_DAYS);
        assertThat(jdbc.sql("""
                SELECT suspension_id, before_state ->> 'suspensionId' AS former, before_state -> 'profile' ->> 'bio' AS bio
                FROM moderation_action WHERE id = ?
                """).param(action.id()).query().singleRow()).containsEntry("suspension_id", next)
                .containsEntry("former", Long.toString(former)).containsEntry("bio", "Write to me");
    }

    @Test
    void theCommentOfAPassageIsMarkedAsASpoiler() {
        long passage = jdbc.sql("""
                INSERT INTO passage_annotation(chapter_id, user_id, block_index, text_hash, start_offset, end_offset, kind, body,
                    is_private, created_at)
                VALUES (?, ?, 3, 'hash', 0, 4, 'COMMENT', 'She dies', false, now()) RETURNING id
                """).params(rows.chapter(novel, 2), author).query(Long.class).single();
        long report = report(reader, Target.PASSAGE_COMMENT, passage);
        when(passageComments.markSpoiler(passage, true)).thenReturn(true);

        var action = service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.MARK_SPOILER, null, null, null));

        assertThat(action.kind()).isEqualTo(ModerationActionKind.MARKED_SPOILER);
        assertThat(jdbc.sql("SELECT before_state ->> 'marked' FROM moderation_action WHERE id = ?").param(action.id())
                .query(String.class).single()).isEqualTo("true");
    }

    @Test
    void aMoveThatDoesNotFitTheCaseChangesNothing() {
        long report = report(reader, Target.CHAPTER_COMMENT, comment);

        assertRefused(ModerationErrorKind.MOVE_NOT_ALLOWED, () -> service.decide(CaseRows.ADMIN, report,
                request(ModerationMoveKind.CLEAR_PROFILE, null, null, null)));
        assertRefused(ModerationErrorKind.MOVE_NOT_ALLOWED, () -> service.decide(CaseRows.ADMIN, report,
                request(ModerationMoveKind.HIDE_UNTIL_CHAPTER, 2L, null, null)));
        assertRefused(ModerationErrorKind.MOVE_NOT_ALLOWED, () -> service.decide(CaseRows.ADMIN, report,
                request(ModerationMoveKind.DISMISS, null, SuspensionLengthType.FINAL, null)));

        verifyNoInteractions(suspensions, members);
        assertThat(waiting()).containsExactly(report);
    }

    @Test
    void whatAnAdministratorWroteIsLeftAloneAndTheirCaseIsOnlySettled() {
        long report = report(reader, Target.CHAPTER_COMMENT, comment);
        doThrow(new ApiException(AccountErrorKind.ADMIN_PROTECTED)).when(members).requireUnprotectedAuthor(author);

        assertRefused(AccountErrorKind.ADMIN_PROTECTED, () -> service.decide(CaseRows.ADMIN, report,
                request(ModerationMoveKind.WARN, null, null, "Stay kind.")));
        assertRefused(AccountErrorKind.ADMIN_PROTECTED, () -> service.hide(CaseRows.ADMIN, Target.CHAPTER_COMMENT, comment));
        verify(chapterComments, never()).hide(anyLong());
        assertThat(waiting()).containsExactly(report);

        service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.DISMISS, null, null, null));
        assertThat(waiting()).isEmpty();
    }

    @Test
    void aClosedCaseIsNotDecidedAgain() {
        long report = report(reader, Target.CHAPTER_COMMENT, comment);
        service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.DISMISS, null, null, null));

        assertRefused(ModerationErrorKind.CASE_NOT_OPEN,
                () -> service.decide(CaseRows.ADMIN, report, request(ModerationMoveKind.DISMISS, null, null, null)));
    }

    @Test
    void aMessageNobodyReportedIsHiddenWithoutAReason() {
        when(chapterComments.hide(comment)).thenReturn(true);

        var action = service.hide(CaseRows.ADMIN, Target.CHAPTER_COMMENT, comment);

        assertThat(action.memberId()).isEqualTo(author);
        assertThat(action.reason()).isNull();
        assertThat(action.undoable()).isTrue();
    }

    @Test
    void hidingAReportedMessageFromElsewhereClosesItsCase() {
        report(reader, Target.CHAPTER_COMMENT, comment);
        when(chapterComments.hide(comment)).thenReturn(true);

        assertThat(service.hide(CaseRows.ADMIN, Target.CHAPTER_COMMENT, comment).reason()).isEqualTo(ReportReason.SPAM);
        assertThat(waiting()).isEmpty();
    }

    @Test
    void aMessageOutOfSightOrUnknownIsNotHidden() {
        assertRefused(ModerationErrorKind.MESSAGE_NOT_SHOWN,
                () -> service.hide(CaseRows.ADMIN, Target.CHAPTER_COMMENT, comment));
        assertRefused(ModerationErrorKind.MESSAGE_NOT_SHOWN, () -> service.hide(CaseRows.ADMIN, Target.POST, 0));
    }

    @ParameterizedTest
    @EnumSource(value = Target.class, names = {"MEMBER", "CONVERSATION"})
    void onlyAMessageIsHidden(Target kind) {
        assertRefused(ModerationErrorKind.MOVE_NOT_ALLOWED, () -> service.hide(CaseRows.ADMIN, kind, author));
        verify(members, never()).clearProfile(anyLong());
        verify(suspensions, never()).suspend(anyLong(), any(), any());
    }

    private long report(long by, Target kind, long target) {
        return cases.report(by, author, kind, target, "SPAM");
    }

    private List<Long> waiting() {
        return jdbc.sql("SELECT id FROM social_report WHERE member_id = ? AND reviewed_at IS NULL ORDER BY id").param(author)
                .query((row, index) -> row.getLong("id")).list();
    }

    private static ModerationDecisionRequest request(ModerationMoveKind move, @Nullable Long chapter,
            @Nullable SuspensionLengthType suspension, @Nullable String message) {
        return new ModerationDecisionRequest(move, ReportReason.SPAM, chapter, suspension, message);
    }

    private static SuspensionResponse suspension(long id) {
        return new SuspensionResponse(id, ReportReason.SPAM, Instant.now(), null);
    }

    private static void assertRefused(ErrorKind code, ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code()).isEqualTo(code));
    }
}
