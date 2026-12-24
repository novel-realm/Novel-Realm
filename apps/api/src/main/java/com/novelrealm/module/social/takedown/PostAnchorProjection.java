package com.novelrealm.module.social.takedown;

import org.jspecify.annotations.Nullable;

/** Where a post stood in its novel. */
public record PostAnchorProjection(@Nullable Long novelId, @Nullable Long chapterId) {}
