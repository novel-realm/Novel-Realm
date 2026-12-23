package com.novelrealm.module.discussion.reaction;

import jakarta.validation.constraints.NotBlank;

import org.jspecify.annotations.Nullable;

/**
 * Puts or removes an emoji on a message.
 *
 * @param active whether the reader wants the emoji on the message, so that the same call twice changes nothing; without
 *     it, as an older app sends, an emoji the reader already put is removed and a new one is added
 */
public record ReactToCommentRequest(
        @NotBlank(message = "{EMOJI_REQUIRED}")
        String emoji,

        @Nullable Boolean active
) {}
