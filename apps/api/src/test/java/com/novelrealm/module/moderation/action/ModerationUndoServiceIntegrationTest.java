package com.novelrealm.module.moderation.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.ClearedProfileProjection;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.discussion.takedown.ChapterCommentTakedownService;
import com.novelrealm.module.insight.InsightViewsGateTest.Rows;
import com.novelrealm.module.moderation.ModerationGateTest;
import com.novelrealm.module.moderation.ModerationGateTest.CaseRows;
import com.novelrealm.module.moderation.action.DoneActionProjection.TargetProjection;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.module.passage.takedown.PassageCommentTakedownService;
import com.novelrealm.module.social.takedown.PostAnchorProjection;
import com.novelrealm.module.social.takedown.PostTakedownService;
import com.novelrealm.platform.web.ApiException;

@ModerationGateTest.OnTheDatabase
class ModerationUndoServiceIntegrationTest {

    private static final FormerStateProjection NOTHING = FormerStateProjection.NOTHING;

    @Autowired private JdbcClient jdbc;
    @Autowired private CommunityReportService reports;
    @Autowired private ModerationLogService log;
    @Autowired private ModerationUndoService undo;
    @Autowired private ChapterCommentTakedownService chapterComments;
    @Autowired private PassageCommentTakedownService passageComments;
    @Autowired private PostTakedownService posts;
    @Autowired private MemberSupervisionService members;
    @Autowired private MemberSuspensionService suspensions;

    private Rows rows;
    private CaseRows cases;
    private long admin;
    private long member;

    @BeforeEach
    void prepare() {
        rows = new Rows(jdbc);
        cases = new CaseRows(jdbc, reports);
        admin = cases.administrator();
        member = rows.member("Noctis", 20);
    }

    @Test
    void eachPartTheActionTouchedReturnsToWhatItWas() {
        var anchor = new PostAnchorProjection(4L, null);
        var profile = new ClearedProfileProjection("Write to me", null, "/uploads/b.jpg");

        undo.undo(act(ModerationActionKind.HID_MESSAGE, Target.CHAPTER_COMMENT, 5, NOTHING.hiding(true)));
        undo.undo(act(ModerationActionKind.MARKED_SPOILER, Target.PASSAGE_COMMENT, 6, NOTHING.marking(true)));
        undo.undo(act(ModerationActionKind.HID_UNTIL_CHAPTER, Target.POST, 7, NOTHING.anchoredOn(anchor)));
        undo.undo(act(ModerationActionKind.CLEARED_PROFILE, Target.MEMBER, member, NOTHING.clearing(profile)));

        verify(chapterComments).restore(5);
        verify(passageComments).markSpoiler(6, false);
        verify(posts).restoreAnchor(7, anchor);
        verify(members).restoreProfile(member, profile);
        verifyNoInteractions(suspensions);
    }

    @Test
    void aMessageTheActionDidNotHideStaysWithdrawn() {
        undo.undo(act(ModerationActionKind.HID_MESSAGE, Target.CHAPTER_COMMENT, 5, NOTHING.hiding(false)));

        verify(chapterComments, never()).restore(anyLong());
    }

    @Test
    void theReportsWaitAgainExceptForAReaderWhoReportedAgainSince() {
        long reader = rows.member("Moonquill", 20);
        long first = cases.report(reader, member, Target.MEMBER, member, "SPAM");
        long second = cases.report(rows.member("Hadriel", 20), member, Target.MEMBER, member, "SPAM");
        long action = act(ModerationActionKind.DISMISSED, Target.MEMBER, member,
                NOTHING.settling(reports.settle(Target.MEMBER, member)));
        long again = cases.report(reader, member, Target.MEMBER, member, "HARASSMENT");

        undo.undo(action);

        assertThat(jdbc.sql("SELECT id FROM social_report WHERE member_id = ? AND reviewed_at IS NULL ORDER BY id").param(member)
                .query((row, index) -> row.getLong("id")).list()).containsExactly(second, again).doesNotContain(first);
    }

    @Test
    void anActionIsUndoneOnce() {
        long action = act(ModerationActionKind.WARNED, null, 0, NOTHING);
        undo.undo(action);

        assertNotUndoable(action);
        assertThat(log.line(action)).hasValueSatisfying(line -> {
            assertThat(line.undoneAt()).isNotNull();
            assertThat(line.undoable()).isFalse();
        });
    }

    @Test
    void aPasswordAForgottenStateAndAClosedAccountCannotBeGivenBack() {
        assertNotUndoable(act(ModerationActionKind.RESET_PASSWORD, null, 0, NOTHING));
        assertNotUndoable(act(ModerationActionKind.CLEARED_PROFILE, Target.MEMBER, member, NOTHING));
        assertNotUndoable(act(ModerationActionKind.RENAMED, null, 0, NOTHING));

        long rename = act(ModerationActionKind.RENAMED, null, 0, NOTHING.renaming("hunter2", "Noctis"));
        jdbc.sql("""
                UPDATE users SET deleted_at = now(), email = NULL, provider = NULL, password = NULL, pseudo = 'Deleted account'
                WHERE id = ?
                """).param(member).update();
        assertNotUndoable(rename);
        verifyNoInteractions(members);
    }

    @Test
    void aFormerPseudoReturnsUnlessTheMemberChoseAnotherSince() {
        long first = act(ModerationActionKind.RENAMED, null, 0, NOTHING.renaming("hunter2", "Noctis"));
        long second = act(ModerationActionKind.RENAMED, null, 0, NOTHING.renaming("hunter2", "Umbra"));

        undo.undo(first);
        undo.undo(second);

        verify(members).rename(member, "hunter2");
        verify(members, never()).rename(member, "Umbra");
    }

    @Test
    void anAnchorOrAProfileReplacedAgainIsUndoneFromTheNewestActionBack() {
        var none = new PostAnchorProjection(4L, null);
        var earlier = new PostAnchorProjection(4L, 100L);
        var firstProfile = new ClearedProfileProjection("Write to me", null, null);
        long firstAnchor = act(ModerationActionKind.HID_UNTIL_CHAPTER, Target.POST, 7, NOTHING.anchoredOn(none));
        long secondAnchor = act(ModerationActionKind.HID_UNTIL_CHAPTER, Target.POST, 7, NOTHING.anchoredOn(earlier));
        long elsewhere = act(ModerationActionKind.HID_UNTIL_CHAPTER, Target.POST, 8, NOTHING.anchoredOn(none));
        long firstClearing = act(ModerationActionKind.CLEARED_PROFILE, Target.MEMBER, member, NOTHING.clearing(firstProfile));
        act(ModerationActionKind.CLEARED_PROFILE, Target.MEMBER, member, NOTHING.clearing(firstProfile));

        assertNotUndoable(firstAnchor);
        assertNotUndoable(firstClearing);
        verifyNoInteractions(posts, members);

        undo.undo(secondAnchor);
        undo.undo(firstAnchor);
        undo.undo(elsewhere);

        var inOrder = inOrder(posts);
        inOrder.verify(posts).restoreAnchor(7, earlier);
        inOrder.verify(posts).restoreAnchor(7, none);
        inOrder.verify(posts).restoreAnchor(8, none);
    }

    @Test
    void undoingASuspensionLiftsItAndRestoresTheOneItReplaced() {
        long former = cases.suspension(member);
        long next = cases.suspension(member);
        when(suspensions.current(member)).thenReturn(Optional.of(suspension(next)));

        undo.undo(suspend(next, former));

        verify(suspensions).lift(member);
        verify(suspensions).restore(former);
    }

    @Test
    void aSuspensionReplacedSinceLeavesTheNewerOneInForce() {
        long first = cases.suspension(member);
        long second = cases.suspension(member);
        jdbc.sql("UPDATE member_suspension SET lifted_at = now() WHERE id = ?").param(first).update();
        when(suspensions.current(member)).thenReturn(Optional.of(suspension(second)));
        long firstAction = suspend(first, null);
        long secondAction = suspend(second, first);

        undo.undo(firstAction);
        verify(suspensions, never()).lift(member);

        undo.undo(secondAction);
        verify(suspensions).lift(member);
        verify(suspensions, never()).restore(anyLong());
    }

    @Test
    void undoingTheEndOfASuspensionPutsItBackUnlessAnotherIsInForce() {
        long lifted = cases.suspension(member);
        when(suspensions.current(member)).thenReturn(Optional.empty()).thenReturn(Optional.of(suspension(lifted + 1)));

        undo.undo(act(ModerationActionKind.LIFTED_SUSPENSION, null, 0, NOTHING.suspendedBy(lifted)));
        undo.undo(act(ModerationActionKind.LIFTED_SUSPENSION, null, 0, NOTHING.suspendedBy(lifted)));

        verify(suspensions).restore(lifted);
        verify(suspensions, never()).suspend(anyLong(), any(), any());
    }

    private long suspend(long suspension, @Nullable Long former) {
        return log.write(new DoneActionProjection(ModerationActionKind.SUSPENDED, member, admin, null, ReportReason.SPAM, null,
                suspension, null, NOTHING.suspendedBy(former))).id();
    }

    private long act(ModerationActionKind kind, @Nullable Target target, long id, FormerStateProjection before) {
        return log.write(new DoneActionProjection(kind, member, admin, target == null ? null : new TargetProjection(target, id),
                null, null, null, null, before)).id();
    }

    private static SuspensionResponse suspension(long id) {
        return new SuspensionResponse(id, ReportReason.SPAM, Instant.now(), null);
    }

    private void assertNotUndoable(long action) {
        assertThatThrownBy(() -> undo.undo(action)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.code()).isEqualTo(ModerationErrorKind.ACTION_NOT_UNDOABLE));
        assertThat(log.actions(null, 0, 50).actions()).filteredOn(line -> line.id() == action)
                .extracting(ModerationActionResponse::undoable).isEqualTo(List.of(false));
    }
}
