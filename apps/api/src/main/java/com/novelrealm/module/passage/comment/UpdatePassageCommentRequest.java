package com.novelrealm.module.passage.comment;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import com.novelrealm.module.passage.annotation.PassageAnnotationEntity;

record UpdatePassageCommentRequest(
        @NotNull(message = "{MESSAGE_EMPTY}")
        @Size(max = PassageAnnotationEntity.MAX_BODY_LENGTH, message = "{MESSAGE_TOO_LONG}") String body,
        @Nullable Boolean spoiler,
        @Nullable List<Long> mentionedUserIds) {}
