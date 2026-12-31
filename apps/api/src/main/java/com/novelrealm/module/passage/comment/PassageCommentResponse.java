package com.novelrealm.module.passage.comment;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;

/**
 * A comment on a passage as it shows: its author by pseudo and avatar, never by email. {@code mine} comes from the
 * token, so the client needs not know its own id. {@code replies} is filled on root comments only, threads being one
 * level deep. {@code myVote} is +1, -1, or 0 when the reader did not vote.
 * {@code spoiler} also covers a marked thread starter. In that case {@code ownSpoiler} gives the reply's mark
 * for editing and for display after the thread starter is revealed.
 * {@code gifId} is the key under which a reader keeps the GIF among their favourite GIFs, null when it cannot be one;
 * its size is null when the GIF was sent without it. A deleted root keeps its replies, with an empty body and a zero
 * user id. A live comment by a former member has {@code authorDeleted}
 * set and keeps its content.
 */
record PassageCommentResponse(
        Long id,
        Long userId,
        @Nullable String pseudo,
        @Nullable String avatarUrl,
        String body,
        boolean spoiler,
        boolean mine,
        Instant createdAt,
        List<MentionResponse> mentions,
        @Nullable String gifUrl,
        @Nullable String gifPreviewUrl,
        @Nullable String gifId,
        @Nullable Integer gifWidth,
        @Nullable Integer gifHeight,
        List<EmojiTallyResponse> reactions,
        List<String> myReactions,
        long likes,
        long dislikes,
        int myVote,
        List<PassageCommentResponse> replies,
        @Schema(defaultValue = "false") boolean authorDeleted,
        @Schema(defaultValue = "false") boolean deleted,
        @Schema(defaultValue = "false") boolean edited,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean ownSpoiler
) {}
