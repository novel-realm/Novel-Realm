package com.novelrealm.module.account.supervision;

import org.jspecify.annotations.Nullable;

/** The biography and the pictures a profile had before the team cleared it. */
public record ClearedProfileProjection(@Nullable String bio, @Nullable String avatarUrl, @Nullable String bannerUrl) {}
