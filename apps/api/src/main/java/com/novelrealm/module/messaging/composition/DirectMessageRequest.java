package com.novelrealm.module.messaging.composition;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record DirectMessageRequest(
        @NotNull(message = "{MESSAGE_CLIENT_ID_REQUIRED}") UUID clientId,
        @NotNull(message = "{MESSAGE_KIND_REQUIRED}") MessageKind kind,
        @Nullable @JsonAlias("body") @Schema(maxLength = 2000) String text,
        @Nullable @Size(max = 2048, message = "{MESSAGE_GIF_URL_TOO_LONG}") String gifUrl,
        @Nullable @Size(max = 2048, message = "{MESSAGE_GIF_PREVIEW_URL_TOO_LONG}") String gifPreviewUrl,
        @Nullable @Size(max = 100, message = "{MESSAGE_GIF_ID_TOO_LONG}") String gifId,
        @Nullable @PositiveOrZero(message = "{INVALID_MESSAGE_GIF}") Integer gifWidth,
        @Nullable @PositiveOrZero(message = "{INVALID_MESSAGE_GIF}") Integer gifHeight,
        @Nullable @Positive(message = "{INVALID_SHARED_OBJECT}") Long objectId,
        @Nullable @Positive(message = "{INVALID_MESSAGE_ID}") Long replyToId,
        @Nullable @Size(max = DirectMessageRequest.MAX_MENTIONS, message = "{TOO_MANY_MESSAGE_MENTIONS}")
        List<@NotNull(message = "{MENTION_MEMBER_REQUIRED}") @Positive(message = "{INVALID_MESSAGE_MEMBER}") Long> mentionedUserIds,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean spoiler,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Positive(message = "{INVALID_SHARED_OBJECT}") Long printId,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Positive(message = "{INVALID_SHARED_OBJECT}") Long quotePostId,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable @Positive(message = "{INVALID_SHARED_OBJECT}") Long quoteMessageId) {

    public static final int MAX_MENTIONS = 5;

    public record EditRequest(
            @NotNull(message = "{MESSAGE_TEXT_REQUIRED}") @JsonAlias("body") @Schema(maxLength = 2000) String text,
            @Nullable @Size(max = MAX_MENTIONS, message = "{TOO_MANY_MESSAGE_MENTIONS}")
            List<@NotNull(message = "{MENTION_MEMBER_REQUIRED}") @Positive(message = "{INVALID_MESSAGE_MEMBER}") Long> mentionedUserIds,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Boolean spoiler) {}
}
