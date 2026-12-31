package com.novelrealm.module.discussion.comment;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

import com.novelrealm.module.discussion.mention.MentionResponse;
import com.novelrealm.module.discussion.reaction.EmojiTallyResponse;

/**
 * A message under a chapter as it shows: its author by pseudo and avatar, never by email. {@code mine} comes from the
 * token, so the client needs not know its own id. A deleted message that still has replies comes as a tombstone:
 * {@code deleted} is true, its body, author, mentions, reactions and votes are empty, its replies stay readable.
 * {@code authorDeleted} marks a live message whose author has closed their account.
 * {@code myVote} is +1, -1, or 0 when the reader did not vote.
 * {@code spoiler} also covers a marked thread starter. In that case {@code ownSpoiler} gives the reply's mark
 * for editing and for display after the thread starter is revealed.
 * {@code gifId} is the key under which a reader keeps the GIF among their favourite GIFs, null when it cannot be one;
 * its size is null when the GIF was sent without it.
 */
@NamedInterface("thread")
public record ChapterCommentResponse(
        Long id,
        @Nullable Long userId,
        @Nullable String pseudo,
        @Nullable String avatarUrl,
        @Nullable String body,
        boolean deleted,
        boolean mine,
        boolean edited,
        Instant createdAt,
        Instant updatedAt,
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
        List<ChapterCommentResponse> replies,
        @Schema(defaultValue = "false") boolean authorDeleted,
        @Schema(defaultValue = "false") boolean spoiler,
        @Schema(defaultValue = "false") boolean removable,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean ownSpoiler
) {}
