package com.novelrealm.module.social.moderation;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.account.directory.SocialReportRequest.ReportReason;

/** {@code kind} is MEMBER, POST or REPLY; a reply's report names its post as well. */
public record SocialReportResponse(long id, long reporterId, long memberId, String kind, @Nullable Long postId,
        @Nullable Long replyId, @Nullable ReportReason reasonCode, @Nullable String reason, Instant createdAt) {}
