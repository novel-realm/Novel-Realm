package com.novelrealm.module.moderation.casefile;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.supervision.SuspensionResponse;

/**
 * A case with what a moderator needs to decide. A private message comes alone: its conversation stays private.
 *
 * @param chapter  where the message stands, or for a post the chapter it is anchored on
 * @param chapters how many chapters the novel has, 0 outside a novel
 * @param thread   what was said around it, oldest first, the reported message included
 * @param images   the pictures reported with it, by their place in the oldest report
 * @param moves    what can be decided, the advised one first
 */
record ModerationCaseDetailResponse(ModerationCaseResponse summary, @Nullable Long novelId, @Nullable String novelTitle,
        @Nullable Long chapter, long chapters, List<ThreadLineResponse> thread, List<CaseReportResponse> reports,
        int images, CaseMemberResponse member, List<ModerationMoveKind> moves) {

    record ThreadLineResponse(long memberId, String pseudo, @Nullable String body, boolean reported) {}

    /** {@code readUpTo} is the furthest chapter of the novel the reporter has reached, null when they never opened it. */
    record CaseReportResponse(long id, long memberId, String pseudo, ReportReason reason, @Nullable String detail,
            @Nullable Long readUpTo, Instant sentAt) {}

    /** {@code sanctions} counts what the team already did about this member, without what it undid. */
    record CaseMemberResponse(long id, String pseudo, Instant joinedAt, long messages, long sanctions,
            @Nullable SuspensionResponse suspension) {}
}
