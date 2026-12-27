package com.novelrealm.module.social.follow;

import jakarta.validation.constraints.NotNull;

import com.novelrealm.module.social.member.MemberSummaryResponse.FollowAlerts;

record MemberAlertsRequest(@NotNull(message = "{FOLLOW_ALERTS_REQUIRED}") FollowAlerts alerts) {}
