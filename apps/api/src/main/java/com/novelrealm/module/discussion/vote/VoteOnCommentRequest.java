package com.novelrealm.module.discussion.vote;

import jakarta.validation.constraints.NotNull;

import org.jspecify.annotations.Nullable;

/**
 * A vote on a message, 1 for or -1 against; the other way switches it.
 *
 * @param active whether the reader wants to vote this way, so that the same call twice changes nothing; without it, as
 *     an older app sends, voting the same way again removes the vote
 */
public record VoteOnCommentRequest(
        @NotNull(message = "{VOTE_REQUIRED}")
        Integer value,

        @Nullable Boolean active
) {}
