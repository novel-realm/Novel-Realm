package com.novelrealm.module.discussion.thread;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** The edited text and the people selected while editing. Existing handles still in the text keep their identity. */
public record UpdateChapterCommentRequest(
        @NotNull(message = "{MESSAGE_EMPTY}")
        @Size(max = 2000, message = "{MESSAGE_TOO_LONG}")
        String body,

        @Nullable List<Long> mentionedUserIds,

        @Nullable Boolean spoiler
) {}
