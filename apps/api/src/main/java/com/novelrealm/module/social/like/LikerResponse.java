package com.novelrealm.module.social.like;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** A member who put a heart, with the fields of {@code ReactorResponse}, so that a client draws both in one row. */
record LikerResponse(
        Long userId,
        String pseudo,
        @Nullable String avatarUrl,
        boolean mine,
        @Schema(defaultValue = "false") boolean authorDeleted
) {}
