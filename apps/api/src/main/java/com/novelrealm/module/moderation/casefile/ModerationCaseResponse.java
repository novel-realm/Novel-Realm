package com.novelrealm.module.moderation.casefile;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.CommunityReportService.Target;
import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/**
 * Every open report about one message, member or conversation.
 *
 * @param id      its newest report
 * @param kind    what it is about
 * @param reason  the reason given most
 * @param excerpt what was reported as it stood then, null when it held no words
 * @param reports how many readers reported it
 */
public record ModerationCaseResponse(long id, Target kind, ReportReason reason, @Nullable String excerpt, long memberId,
        String pseudo, long reports, Instant reportedAt) {}
