package com.novelrealm.module.moderation.action;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/**
 * An action to write in the log.
 *
 * @param target       the message or the profile it is about, null when it is about the account
 * @param detail       what the kind does not say
 * @param suspensionId the suspension decided with it
 * @param message      what the member is told by mail
 */
public record DoneActionProjection(ModerationActionKind kind, long memberId, long adminId, @Nullable TargetProjection target,
        @Nullable ReportReason reason, @Nullable String detail, @Nullable Long suspensionId, @Nullable String message,
        FormerStateProjection before) {

    public record TargetProjection(Target kind, long id) {}
}
