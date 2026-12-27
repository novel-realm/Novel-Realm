package com.novelrealm.module.moderation.decision;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.CommunityReportService;
import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.account.supervision.MemberSupervisionService;
import com.novelrealm.module.account.supervision.MemberSuspensionService;
import com.novelrealm.module.account.supervision.SuspensionResponse;
import com.novelrealm.module.moderation.action.DoneActionProjection;
import com.novelrealm.module.moderation.action.DoneActionProjection.TargetProjection;
import com.novelrealm.module.moderation.action.FormerStateProjection;
import com.novelrealm.module.moderation.action.MessageTakedownService;
import com.novelrealm.module.moderation.action.ModerationActionKind;
import com.novelrealm.module.moderation.action.ModerationActionResponse;
import com.novelrealm.module.moderation.action.ModerationLogService;
import com.novelrealm.module.moderation.casefile.ModerationMoveKind;
import com.novelrealm.module.moderation.casefile.OpenCaseProjection;
import com.novelrealm.module.moderation.casefile.OpenCaseService;
import com.novelrealm.module.moderation.failure.ModerationErrorKind;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind.Platform;

/** Applies what a moderator decides, settles the reports, and writes it in the log. */
@Service
@Transactional
class CaseDecisionService {

    private final OpenCaseService cases;
    private final MessageTakedownService messages;
    private final MemberSupervisionService members;
    private final MemberSuspensionService suspensions;
    private final CommunityReportService reports;
    private final UserDirectoryService directory;
    private final ModerationLogService log;

    CaseDecisionService(OpenCaseService cases, MessageTakedownService messages, MemberSupervisionService members,
            MemberSuspensionService suspensions, CommunityReportService reports, UserDirectoryService directory,
            ModerationLogService log) {
        this.cases = cases;
        this.messages = messages;
        this.members = members;
        this.suspensions = suspensions;
        this.reports = reports;
        this.directory = directory;
        this.log = log;
    }

    /** Locks the member, the message then its reports, in the order of a reader who sends a report. */
    ModerationActionResponse decide(String admin, long caseId, ModerationDecisionRequest request) {
        OpenCaseProjection open = cases.find(caseId).orElseThrow(() -> new ApiException(ModerationErrorKind.CASE_NOT_OPEN));
        requireAllowed(open, request);

        long memberId = open.summary().memberId();

        if (request.move() != ModerationMoveKind.DISMISS) {
            members.requireUnprotectedAuthor(memberId);
        }

        TargetProjection target = new TargetProjection(open.summary().kind(), open.targetId());
        FormerStateProjection before = FormerStateProjection.NOTHING;
        Long suspensionId = null;

        if (request.suspension() != null) {
            before = before.suspendedBy(suspensions.current(memberId).map(SuspensionResponse::id).orElse(null));
            suspensionId = suspensions.suspend(memberId, request.reason(), request.suspension()).id();
        }

        before = apply(open, request, before);
        List<Long> settled = reports.settle(target.kind(), target.id());

        // Another moderator decided while this one waited: nothing of this decision stays.
        if (!settled.contains(caseId)) {
            throw new ApiException(ModerationErrorKind.CASE_NOT_OPEN);
        }

        return log.write(new DoneActionProjection(kindOf(request.move()), memberId, directory.requireIdByEmail(admin), target,
                request.reason(), request.move() == ModerationMoveKind.HIDE_UNTIL_CHAPTER ? String.valueOf(request.chapter()) : null,
                suspensionId, request.words(), before.settling(settled)));
    }

    ModerationActionResponse hide(String admin, Target kind, long id) {
        long author = messages.authorOf(kind, id).orElseThrow(() -> new ApiException(ModerationErrorKind.MESSAGE_NOT_SHOWN));
        members.requireUnprotectedAuthor(author);

        if (!messages.hide(kind, id)) {
            throw new ApiException(ModerationErrorKind.MESSAGE_NOT_SHOWN);
        }

        ReportReason reason = cases.about(kind, id).map(open -> open.summary().reason()).orElse(null);
        List<Long> settled = reports.settle(kind, id);

        return log.write(new DoneActionProjection(ModerationActionKind.HID_MESSAGE, author, directory.requireIdByEmail(admin),
                new TargetProjection(kind, id), reason, null, null, null,
                FormerStateProjection.NOTHING.hiding(true).settling(settled)));
    }

    /** A report without a cause suspends nobody. */
    private static void requireAllowed(OpenCaseProjection open, ModerationDecisionRequest request) {
        boolean suspendsNobody = request.move() == ModerationMoveKind.DISMISS && request.suspension() != null;

        if (suspendsNobody || !open.moves().contains(request.move())) {
            throw new ApiException(ModerationErrorKind.MOVE_NOT_ALLOWED);
        }

        if (request.move() == ModerationMoveKind.HIDE_UNTIL_CHAPTER && request.chapter() == null) {
            throw new ApiException(Platform.FIELD_REQUIRED);
        }
    }

    /** A message its author withdrew since the report is left as it is. */
    private FormerStateProjection apply(OpenCaseProjection open, ModerationDecisionRequest request, FormerStateProjection before) {
        Target kind = open.summary().kind();
        long target = open.targetId();

        return switch (request.move()) {
            case DISMISS, WARN -> before;
            case HIDE -> before.hiding(messages.hide(kind, target));
            case MARK_SPOILER -> before.marking(messages.markSpoiler(kind, target, true));
            case HIDE_UNTIL_CHAPTER -> open.place().withdrawn() || request.chapter() == null ? before
                    : before.anchoredOn(messages.anchor(target, request.chapter()));
            case CLEAR_PROFILE -> before.clearing(members.clearProfile(target));
        };
    }

    private static ModerationActionKind kindOf(ModerationMoveKind move) {
        return switch (move) {
            case DISMISS -> ModerationActionKind.DISMISSED;
            case WARN -> ModerationActionKind.WARNED;
            case MARK_SPOILER -> ModerationActionKind.MARKED_SPOILER;
            case HIDE -> ModerationActionKind.HID_MESSAGE;
            case HIDE_UNTIL_CHAPTER -> ModerationActionKind.HID_UNTIL_CHAPTER;
            case CLEAR_PROFILE -> ModerationActionKind.CLEARED_PROFILE;
        };
    }
}
