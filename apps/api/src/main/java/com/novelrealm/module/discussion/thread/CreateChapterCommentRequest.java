package com.novelrealm.module.discussion.thread;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.discussion.message.CommentContentRequest;

/** A root or a reply to any live message. A GIF may stand alone. */
public record CreateChapterCommentRequest(
        @Size(max = 2000, message = "{MESSAGE_TOO_LONG}")
        @Nullable String body,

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

        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean spoiler
) implements CommentContentRequest {}
