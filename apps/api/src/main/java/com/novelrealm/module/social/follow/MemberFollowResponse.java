package com.novelrealm.module.social.follow;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.social.member.MemberSummaryResponse.FollowAlerts;
import com.novelrealm.module.social.member.MemberSummaryResponse.MemberRelationStatus;

public record MemberFollowResponse(MemberRelationStatus relation,
        @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Nullable FollowAlerts alerts) {}
