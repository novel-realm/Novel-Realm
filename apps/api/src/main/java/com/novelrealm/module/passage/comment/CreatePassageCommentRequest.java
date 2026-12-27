package com.novelrealm.module.passage.comment;

import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.CommentContentRequest;
import com.novelrealm.module.passage.annotation.AnchorRequest;
import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;

record CreatePassageCommentRequest(
        @NotNull(message = "{BLOCK_REQUIRED}")
        @Min(value = 0, message = "{BLOCK_INDEX_INVALID}")
        Integer blockIndex,

        @Size(max = PassageAnnotationEntity.MAX_BODY_LENGTH, message = "{MESSAGE_TOO_LONG}")
        @Nullable String body,

        @Nullable Boolean spoiler,

        @Nullable Long parentId,

        @Nullable List<Long> mentionedUserIds,

        @Size(max = 500, message = "{COMMENT_GIF_URL_TOO_LONG}")
        @Nullable String gifUrl,

        @Size(max = 500, message = "{COMMENT_GIF_URL_TOO_LONG}")
        @Nullable String gifPreviewUrl,

        @Size(max = 100, message = "{GIF_ID_TOO_LONG}")
        @Nullable String gifId,

        @PositiveOrZero(message = "{GIF_SIZE_INVALID}")
        @Nullable Integer gifWidth,

        @PositiveOrZero(message = "{GIF_SIZE_INVALID}")
        @Nullable Integer gifHeight,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String textHash,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String prevHash,

        @Pattern(regexp = AnchorRequest.HASH_PATTERN, message = "{ANCHOR_INVALID}")
        @Nullable String nextHash,

        @Size(max = PassageAnnotationEntity.MAX_EXCERPT_LENGTH, message = "{EXCERPT_TOO_LONG}")
        @Nullable String excerpt
) implements CommentContentRequest {
    AnchorRequest anchor() {
        return new AnchorRequest(blockIndex, textHash, prevHash, nextHash);
    }

    boolean isSpoiler() {
        return Boolean.TRUE.equals(spoiler);
    }
}
