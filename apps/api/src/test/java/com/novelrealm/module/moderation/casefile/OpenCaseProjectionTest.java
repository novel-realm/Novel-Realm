package com.novelrealm.module.moderation.casefile;

import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.CLEAR_PROFILE;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.DISMISS;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.HIDE;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.HIDE_UNTIL_CHAPTER;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.MARK_SPOILER;
import static com.novelrealm.module.moderation.casefile.ModerationMoveKind.WARN;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

class OpenCaseProjectionTest {

    private static final CasePlaceProjection IN_A_NOVEL = new CasePlaceProjection(4L, "Lantern City", 2L, 3, false, false, false, 1L);
    private static final CasePlaceProjection NOWHERE = new CasePlaceProjection(null, null, null, 0, false, false, false, null);

    @Test
    void aSpoilerInTheCommentOfAPassageIsMarkedRatherThanHidden() {
        assertThat(open(Target.PASSAGE_COMMENT, ReportReason.SPOILER, IN_A_NOVEL).moves())
                .containsExactly(MARK_SPOILER, HIDE, WARN, DISMISS);
        assertThat(open(Target.PASSAGE_COMMENT, ReportReason.SPAM, IN_A_NOVEL).moves())
                .containsExactly(HIDE, MARK_SPOILER, WARN, DISMISS);
    }

    @Test
    void aCommentAlreadyMarkedCanOnlyBeHidden() {
        var marked = new CasePlaceProjection(4L, "Lantern City", 2L, 3, true, false, false, 1L);

        assertThat(open(Target.PASSAGE_COMMENT, ReportReason.SPOILER, marked).moves()).containsExactly(HIDE, WARN, DISMISS);
    }

    @Test
    void aPostWaitsForAChapterOnlyWhenItIsAboutANovelAndSharesNoQuote() {
        var quote = new CasePlaceProjection(4L, "Lantern City", 2L, 3, false, true, false, 1L);

        assertThat(open(Target.POST, ReportReason.SPOILER, IN_A_NOVEL).moves())
                .containsExactly(HIDE_UNTIL_CHAPTER, HIDE, WARN, DISMISS);
        assertThat(open(Target.POST, ReportReason.HARASSMENT, IN_A_NOVEL).moves())
                .containsExactly(HIDE, HIDE_UNTIL_CHAPTER, WARN, DISMISS);
        assertThat(open(Target.POST, ReportReason.SPOILER, NOWHERE).moves()).containsExactly(HIDE, WARN, DISMISS);
        assertThat(open(Target.POST, ReportReason.SPOILER, quote).moves()).containsExactly(HIDE, WARN, DISMISS);
    }

    @ParameterizedTest
    @EnumSource(value = Target.class, names = {"CHAPTER_COMMENT", "REPLY", "REVIEW", "MESSAGE"})
    void anyOtherMessageIsHidden(Target kind) {
        assertThat(open(kind, ReportReason.SPOILER, IN_A_NOVEL).moves()).containsExactly(HIDE, WARN, DISMISS);
    }

    @Test
    void aProfileIsClearedAndAConversationIsLeftAlone() {
        assertThat(open(Target.MEMBER, ReportReason.IMPERSONATION, NOWHERE).moves()).containsExactly(CLEAR_PROFILE, WARN, DISMISS);
        assertThat(open(Target.CONVERSATION, ReportReason.SPAM, NOWHERE).moves()).containsExactly(WARN, DISMISS);
    }

    private static OpenCaseProjection open(Target kind, ReportReason reason, CasePlaceProjection place) {
        return new OpenCaseProjection(new ModerationCaseResponse(9, kind, reason, null, 7, "Noctis", 1, Instant.EPOCH), 5, 9, place);
    }
}
